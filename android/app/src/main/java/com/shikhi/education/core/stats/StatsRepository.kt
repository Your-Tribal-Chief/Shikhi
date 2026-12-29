package com.shikhi.education.core.stats

import com.shikhi.education.core.bank.QuestionBank
import com.shikhi.education.core.data.SettingsRepository
import com.shikhi.education.core.data.StudyRepository
import com.shikhi.education.core.exam.ExamRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/** Merges verified exam results with practice done on this phone. */
@Singleton
class StatsRepository @Inject constructor(
    study: StudyRepository,
    exams: ExamRepository,
    private val bank: QuestionBank,
    private val settings: SettingsRepository,
) {
    val activity: Flow<List<Activity>> = combine(study.observeResults(), exams.results) { practice, results ->
        val language = settings.currentLanguage()
        val a = practice.map {
            Activity(
                at = it.completedAt, subjectId = it.subjectId, title = subjectName(it.subjectId),
                total = it.total, correct = it.correct, incorrect = it.incorrect,
                obtained = it.correct.toDouble(), totalMarks = it.total.toDouble(), durationSec = it.durationSec, verified = false,
            )
        }
        val b = results.map {
            Activity(it.submittedAt, it.subjectId, it.title.resolve(language), it.total, it.correct, it.incorrect, it.obtained, it.totalMarks, it.durationSec, true)
        }
        (a + b).sortedByDescending { it.at }
    }

    fun subjectName(id: String): String = bank.subjectName(id)?.resolve(settings.currentLanguage()) ?: id
}
