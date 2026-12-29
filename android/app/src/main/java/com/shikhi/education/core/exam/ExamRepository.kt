package com.shikhi.education.core.exam

import com.google.firebase.firestore.AggregateField
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.shikhi.education.core.data.AuthRepository
import com.shikhi.education.core.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

data class LeaderboardView(
    val entries: List<LeaderboardEntry>,
    val mine: LeaderboardEntry?,
    val myRank: Int?,
    val participants: Int,
    val average: Double?,
)

/**
 * Ranked exams. The phone only proposes a score: Firestore Security Rules recompute it from the
 * locked answers and the hidden key, and refuse anything else.
 */
@Singleton
class ExamRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: AuthRepository,
) {
    private val _results = MutableStateFlow<List<ExamResult>>(emptyList())
    val results: StateFlow<List<ExamResult>> = _results.asStateFlow()

    private fun uid(): String = auth.currentUid ?: error("signed out")
    private fun docId(examId: String) = "${uid()}_$examId"
    private fun attemptRef(examId: String) = db.collection("exam_attempts").document(docId(examId))
    private fun resultRef(examId: String) = db.collection("exam_results").document(docId(examId))

    private suspend fun DocumentReference.server(): Map<String, Any?>? =
        withTimeout(TIMEOUT) { get(Source.SERVER).await() }.data

    suspend fun paper(examId: String): ExamPaper? = try {
        db.collection("exams").document(examId).server()?.let { ExamMappers.paper(examId, it) }
    } catch (e: FirebaseFirestoreException) {
        // The rules answer "denied" for papers that do not exist or have not opened yet.
        if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) null else throw e
    }

    suspend fun attempt(examId: String): ExamAttempt? = attemptRef(examId).server()?.let(ExamMappers::attempt)

    private suspend fun result(examId: String): ExamResult? = resultRef(examId).server()?.let(ExamMappers::result)

    suspend fun overview(examId: String): Result<ExamOverview> = guarded {
        val paper = paper(examId) ?: return@guarded ExamOverview(null, null, null)
        val attempt = attempt(examId)
        ExamOverview(paper, attempt, if (attempt?.submitted == true) result(examId) else null)
    }

    suspend fun start(examId: String): Result<ExamAttempt> = guarded {
        attempt(examId) ?: run {
            val data = mapOf(
                "userId" to uid(), "examId" to examId, "status" to "in_progress", "startedAt" to FieldValue.serverTimestamp(),
            )
            withTimeout(TIMEOUT) { attemptRef(examId).set(data).await() }
            attempt(examId) ?: error("attempt not stored")
        }
    }

    /** Locks the answers. If the reply is lost, the stored attempt decides whether it worked. */
    suspend fun submit(examId: String, answers: Map<String, String>): Result<ExamAttempt> = guarded {
        try {
            withTimeout(TIMEOUT) {
                attemptRef(examId).update(
                    mapOf("status" to "submitted", "answers" to answers, "submittedAt" to FieldValue.serverTimestamp()),
                ).await()
            }
        } catch (e: Exception) {
            val stored = attempt(examId)
            if (stored?.submitted == true) return@guarded stored
            throw e
        }
        attempt(examId)?.takeIf { it.submitted } ?: error("not submitted")
    }

    suspend fun key(examId: String): Result<ExamKey> = guarded {
        ExamMappers.key(db.collection("exam_keys").document(examId).server() ?: error("no key"))
    }

    /** Scores a submitted attempt and stores result + leaderboard points in one atomic batch. */
    suspend fun finalize(paper: ExamPaper, attempt: ExamAttempt, key: ExamKey, profile: UserProfile): Result<ExamResult> = guarded {
        result(paper.id)?.let { return@guarded it }
        val submittedAt = attempt.submittedAt ?: error("not submitted")
        val score = ExamGrading.score(paper.questions.map { it.slot }, attempt.answers, key.answers, paper.marksPerQuestion, paper.negativeMark)
        val totalMarks = paper.questions.size * paper.marksPerQuestion
        val raw = db.collection("exams").document(paper.id).server().orEmpty()
        val rawAttempt = attemptRef(paper.id).server().orEmpty()
        val data = mapOf(
            "userId" to uid(), "examId" to paper.id, "type" to raw["type"], "title" to raw["title"],
            "classLevel" to paper.classLevel, "subjectId" to paper.subjectId, "total" to paper.questions.size,
            "correct" to score.correct, "incorrect" to score.incorrect, "unanswered" to score.unanswered,
            "obtained" to ExamGrading.number(score.obtained), "totalMarks" to ExamGrading.number(totalMarks),
            "durationSec" to ((submittedAt - attempt.startedAt) / 1000).toInt().coerceIn(0, paper.durationSec + 120),
            "submittedAt" to rawAttempt["submittedAt"],
        )
        val withBoards = profile.leaderboardOptIn && runCatching {
            val boards = ExamCalendar.boardsFor(paper.classLevel, submittedAt, paper.id)
                .map { db.collection("leaderboards").document(it).collection("entries").document(uid()) }
            val old = boards.associateWith { ref -> ref.server()?.let { ExamMappers.entry(uid(), it) } }
            val batch = db.batch().set(resultRef(paper.id), data)
            old.forEach { (ref, e) ->
                batch.set(
                    ref,
                    mapOf(
                        "displayName" to profile.displayName,
                        "points" to ExamGrading.number((e?.points ?: 0.0) + score.obtained),
                        "possible" to ExamGrading.number((e?.possible ?: 0.0) + totalMarks),
                        "exams" to (e?.exams ?: 0) + 1,
                        "lastResultId" to docId(paper.id),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            withTimeout(TIMEOUT) { batch.commit().await() }
        }.isSuccess
        if (!withBoards && result(paper.id) == null) withTimeout(TIMEOUT) { resultRef(paper.id).set(data).await() }
        val stored = result(paper.id) ?: error("result not stored")
        _results.value = (_results.value.filterNot { it.examId == stored.examId } + stored).sortedByDescending { it.submittedAt }
        stored
    }

    suspend fun refreshResults(): Result<Unit> = guarded {
        val snap = db.collection("exam_results").whereEqualTo("userId", uid()).get().await()
        _results.value = snap.documents.mapNotNull { ExamMappers.result(it.data.orEmpty()) }.sortedByDescending { it.submittedAt }
    }

    suspend fun leaderboard(boardId: String): Result<LeaderboardView> = guarded {
        val entries = db.collection("leaderboards").document(boardId).collection("entries")
        val top = withTimeout(TIMEOUT) {
            entries.orderBy("points", Query.Direction.DESCENDING).limit(50).get(Source.SERVER).await()
        }.documents.map { ExamMappers.entry(it.id, it.data.orEmpty()) }
        if (top.isEmpty()) return@guarded LeaderboardView(emptyList(), null, null, 0, null)
        val mine = top.firstOrNull { it.uid == uid() } ?: entries.document(uid()).server()?.let { ExamMappers.entry(uid(), it) }
        val rank = mine?.let { me ->
            entries.whereGreaterThan("points", ExamGrading.number(me.points)).count().get(AggregateSource.SERVER).await().count.toInt() + 1
        }
        val average = AggregateField.average("points")
        val all = entries.aggregate(AggregateField.count(), average).get(AggregateSource.SERVER).await()
        LeaderboardView(top, mine, rank, all.count.toInt(), all.get(average))
    }

    /** Removes the student's name and points from every board they appear on. */
    suspend fun leaveLeaderboards() {
        refreshResults().getOrThrow()
        val refs = _results.value.flatMap { ExamCalendar.boardsFor(it.classLevel, it.submittedAt, it.examId) }.distinct()
            .map { db.collection("leaderboards").document(it).collection("entries").document(uid()) }
        refs.chunked(200).forEach { part ->
            val batch = db.batch()
            part.forEach { batch.delete(it) }
            withTimeout(TIMEOUT) { batch.commit().await() }
        }
    }

    fun clear() { _results.value = emptyList() }

    private suspend fun <T> guarded(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        Result.failure(java.io.IOException("timeout", e))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private companion object {
        const val TIMEOUT = 20_000L
    }
}
