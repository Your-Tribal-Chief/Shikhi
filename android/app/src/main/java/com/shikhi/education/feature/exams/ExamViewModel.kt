package com.shikhi.education.feature.exams

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.shikhi.education.core.data.AuthRepository
import com.shikhi.education.core.data.SettingsRepository
import com.shikhi.education.core.database.ExamDraftEntity
import com.shikhi.education.core.database.StudyDao
import com.shikhi.education.core.exam.ExamAttempt
import com.shikhi.education.core.exam.ExamPaper
import com.shikhi.education.core.exam.ExamRepository
import com.shikhi.education.core.exam.ExamResult
import com.shikhi.education.core.model.UserProfile
import com.shikhi.education.core.practice.PracticeEngine
import com.shikhi.education.core.practice.QuestionOutcome
import com.shikhi.education.core.tutor.TutorInbox
import com.shikhi.education.feature.practice.PracticePhase
import com.shikhi.education.feature.practice.PracticeUiState
import com.shikhi.education.feature.practice.tutorPrompt
import com.shikhi.education.ui.navigation.ExamRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject

enum class ExamPhase { LOADING, UNAVAILABLE, INTRO, ANSWERING, SUBMITTING, SUBMIT_FAILED, EXPIRED, RESULT, ERROR }

data class ExamUiState(
    val phase: ExamPhase = ExamPhase.LOADING,
    val paper: ExamPaper? = null,
    val session: PracticeUiState = PracticeUiState(),
    val result: ExamResult? = null,
    val reviewOpen: Boolean = false,
    val busy: Boolean = false,
)

@HiltViewModel
class ExamViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val exams: ExamRepository,
    private val dao: StudyDao,
    private val auth: AuthRepository,
    private val settings: SettingsRepository,
    private val inbox: TutorInbox,
) : ViewModel() {
    private val examId = savedStateHandle.toRoute<ExamRoute>().examId
    private val _state = MutableStateFlow(ExamUiState())
    val state: StateFlow<ExamUiState> = _state.asStateFlow()
    private var profile: UserProfile? = null
    private var timer: Job? = null
    private var clockOffset = 0L
    private val json = Json

    fun load(profile: UserProfile) {
        if (this.profile != null && _state.value.phase != ExamPhase.ERROR) return
        this.profile = profile
        _state.value = ExamUiState()
        viewModelScope.launch {
            val overview = exams.overview(examId).getOrElse { _state.update { it.copy(phase = ExamPhase.ERROR) }; return@launch }
            val paper = overview.paper ?: run { _state.update { it.copy(phase = ExamPhase.UNAVAILABLE) }; return@launch }
            _state.update { it.copy(paper = paper) }
            val attempt = overview.attempt
            when {
                attempt == null -> _state.update {
                    it.copy(phase = if (System.currentTimeMillis() < paper.closesAt) ExamPhase.INTRO else ExamPhase.UNAVAILABLE)
                }
                attempt.submitted -> showResult(paper, attempt)
                else -> resume(paper, attempt)
            }
        }
    }

    fun start() {
        val paper = _state.value.paper ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val attempt = exams.start(examId).getOrElse { _state.update { it.copy(busy = false, phase = ExamPhase.ERROR) }; return@launch }
            // The server clock decides; remember how far this phone's clock is off.
            clockOffset = attempt.startedAt - System.currentTimeMillis()
            dao.upsertExamDraft(ExamDraftEntity(examId, "{}", clockOffset))
            answer(paper, attempt, emptyMap())
        }
    }

    private suspend fun resume(paper: ExamPaper, attempt: ExamAttempt) {
        val draft = dao.examDraft(examId)
        clockOffset = draft?.clockOffsetMs ?: 0L
        val answers = draft?.let { runCatching { json.decodeFromString<Map<String, String>>(it.answersJson) }.getOrNull() }.orEmpty()
        if (remainingMs(paper, attempt.startedAt - clockOffset) < -GRACE_MS) {
            _state.update { it.copy(phase = ExamPhase.EXPIRED) }
        } else {
            answer(paper, attempt, answers)
        }
    }

    private fun remainingMs(paper: ExamPaper, localStart: Long) = localStart + paper.durationSec * 1000L - System.currentTimeMillis()

    private fun session(paper: ExamPaper) = paper.session(auth.currentUid.orEmpty())

    private fun answer(paper: ExamPaper, attempt: ExamAttempt, answers: Map<String, String>) {
        val localStart = attempt.startedAt - clockOffset
        _state.update {
            it.copy(
                phase = ExamPhase.ANSWERING, busy = false,
                session = PracticeUiState(
                    phase = PracticePhase.ANSWERING, questions = session(paper), answers = answers,
                    startedAt = localStart, limitSec = paper.durationSec, language = settings.currentLanguage(),
                ),
            )
        }
        timer = viewModelScope.launch {
            delay(remainingMs(paper, localStart).coerceAtLeast(0))
            submit()
        }
    }

    fun choose(slot: String, key: String) {
        if (_state.value.phase != ExamPhase.ANSWERING) return
        _state.update { it.copy(session = it.session.copy(answers = it.session.answers + (slot to key))) }
        val answers = _state.value.session.answers
        viewModelScope.launch { dao.upsertExamDraft(ExamDraftEntity(examId, json.encodeToString(answers), clockOffset)) }
    }

    fun mark(slot: String) = _state.update {
        val m = it.session.marked
        it.copy(session = it.session.copy(marked = if (slot in m) m - slot else m + slot))
    }

    fun goTo(i: Int) = _state.update { it.copy(session = it.session.copy(current = i.coerceIn(0, it.session.questions.lastIndex))) }

    fun submit() {
        val s = _state.value
        val paper = s.paper ?: return
        if (s.phase != ExamPhase.ANSWERING && s.phase != ExamPhase.SUBMIT_FAILED) return
        _state.update { it.copy(phase = ExamPhase.SUBMITTING) }
        // A new job: cancelling the timer must not cancel the submission it started.
        viewModelScope.launch {
            val attempt = exams.submit(examId, s.session.answers).getOrElse {
                _state.update { it.copy(phase = ExamPhase.SUBMIT_FAILED) }
                return@launch
            }
            timer?.cancel()
            showResult(paper, attempt)
        }
    }

    private suspend fun showResult(paper: ExamPaper, attempt: ExamAttempt) {
        val key = exams.key(paper.id).getOrElse { _state.update { it.copy(phase = ExamPhase.ERROR) }; return }
        val result = exams.finalize(paper, attempt, key, profile ?: return).getOrElse { _state.update { it.copy(phase = ExamPhase.ERROR) }; return }
        // Fill in the now readable key so the shared review component can be used.
        val questions = session(paper).map { q ->
            q.copy(mcq = q.mcq.copy(correctOption = key.answers[q.mcq.id].orEmpty(), explanation = key.explanations[q.mcq.id]))
        }
        val score = PracticeEngine.grade(questions, attempt.answers, paper.marksPerQuestion, paper.negativeMark)
        _state.update {
            it.copy(
                phase = ExamPhase.RESULT, result = result,
                reviewOpen = System.currentTimeMillis() >= paper.releaseAt,
                session = PracticeUiState(
                    phase = PracticePhase.RESULT, questions = questions, answers = attempt.answers, score = score,
                    durationSec = result.durationSec, language = settings.currentLanguage(),
                ),
            )
        }
    }

    fun explain(outcome: QuestionOutcome) { inbox.pending.value = tutorPrompt(outcome, _state.value.session.language) }

    private companion object {
        const val GRACE_MS = 100_000L
    }
}
