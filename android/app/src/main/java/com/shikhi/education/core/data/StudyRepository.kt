package com.shikhi.education.core.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.shikhi.education.core.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Date
import com.shikhi.education.core.bank.QuestionBank
import com.shikhi.education.core.database.BundleEntity
import com.shikhi.education.core.database.CurriculumDao
import com.shikhi.education.core.database.PracticeResultEntity
import com.shikhi.education.core.database.QuestionStatEntity
import com.shikhi.education.core.database.StudyDao
import com.shikhi.education.core.database.WrittenDraftEntity
import com.shikhi.education.core.model.ChapterBundle
import com.shikhi.education.core.model.Mcq
import com.shikhi.education.core.practice.PracticeMode
import com.shikhi.education.core.practice.PracticeScore
import com.shikhi.education.core.practice.QuestionStat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

interface StudyRepository {
    fun observeBundle(chapterId: String): Flow<ChapterBundle?>
    /** Downloads the chapter bundle only when the cached version differs from the chapter's. */
    suspend fun refreshBundle(chapterId: String): Result<Boolean>
    suspend fun bundle(chapterId: String): ChapterBundle?
    suspend fun stats(chapterId: String): Map<String, QuestionStat>
    /** Every bundled question of a subject, for full-subject tests. */
    suspend fun subjectQuestions(subjectId: String): List<Mcq>
    suspend fun allStats(): Map<String, QuestionStat>
    fun observeResults(): Flow<List<PracticeResultEntity>>
    suspend fun savePractice(
        subjectId: String,
        chapterId: String,
        mode: PracticeMode,
        score: PracticeScore,
        durationSec: Int,
        newStats: Map<String, QuestionStat>,
    )
    fun observeDraft(questionId: String): Flow<String>
    suspend fun saveDraft(questionId: String, text: String)
    /** Uploads unsynced offline practice results (always marked unverified on the server). */
    suspend fun syncPending(): Int
    suspend fun clearAll()
}

@Singleton
class DefaultStudyRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val studyDao: StudyDao,
    private val curriculumDao: CurriculumDao,
    private val authRepository: AuthRepository,
    private val bank: QuestionBank,
    private val settings: SettingsRepository,
    @ApplicationScope private val appScope: CoroutineScope,
) : StudyRepository {

    private val syncMutex = Mutex()

    private val json = Json { ignoreUnknownKeys = true }

    private fun decode(entity: BundleEntity?): ChapterBundle? =
        entity?.let { runCatching { json.decodeFromString(ChapterBundle.serializer(), it.json) }.getOrNull() }

    /** Reviewed online content + computed questions from the APK + (only if switched on) drafts. */
    private suspend fun merge(chapterId: String, remote: ChapterBundle?, showDrafts: Boolean): ChapterBundle? {
        val computed = bank.questions(chapterId)
        val drafts = if (showDrafts) bank.drafts(chapterId) else null
        if (remote == null && computed.isEmpty() && drafts == null) return null
        val base = remote ?: ChapterBundle(chapterId, bank.subjectOf(chapterId).orEmpty(), "bank")
        return base.copy(
            mcq = base.mcq + computed + drafts?.mcq.orEmpty(),
            written = base.written + drafts?.written.orEmpty(),
            topics = base.topics + drafts?.topics.orEmpty(),
        )
    }

    override fun observeBundle(chapterId: String): Flow<ChapterBundle?> =
        combine(studyDao.observeBundle(chapterId), settings.showDrafts) { entity, drafts ->
            merge(chapterId, decode(entity), drafts)
        }

    override suspend fun bundle(chapterId: String): ChapterBundle? =
        merge(chapterId, decode(studyDao.bundle(chapterId)), settings.showDrafts.first())

    override suspend fun subjectQuestions(subjectId: String): List<Mcq> = bank.allQuestions(subjectId)

    override suspend fun allStats(): Map<String, QuestionStat> = studyDao.allStats().associate {
        it.questionId to QuestionStat(it.attempts, it.correct, it.lastCorrect, it.lastAnsweredAt)
    }

    override fun observeResults(): Flow<List<PracticeResultEntity>> = studyDao.observeResults()

    override suspend fun refreshBundle(chapterId: String): Result<Boolean> = runCatching {
        // Practice sets that exist only in the APK have nothing to download.
        val chapter = curriculumDao.chapter(chapterId) ?: if (bank.subjectOf(chapterId) != null) return@runCatching false else null
        val expected = chapter?.bundleVersion
        val cached = studyDao.bundle(chapterId)
        if (cached != null && expected != null && cached.version == expected) return@runCatching false
        val snapshot = db.collection("content_bundles").document(chapterId).get().await()
        val bundle = FirestoreMappers.bundleFromMap(snapshot.data.orEmpty())
            ?: error("bundle $chapterId missing or malformed")
        studyDao.upsertBundle(
            BundleEntity(chapterId, bundle.version, json.encodeToString(ChapterBundle.serializer(), bundle), System.currentTimeMillis()),
        )
        true
    }

    override suspend fun stats(chapterId: String): Map<String, QuestionStat> =
        studyDao.statsForChapter(chapterId).associate {
            it.questionId to QuestionStat(it.attempts, it.correct, it.lastCorrect, it.lastAnsweredAt)
        }

    override suspend fun savePractice(
        subjectId: String,
        chapterId: String,
        mode: PracticeMode,
        score: PracticeScore,
        durationSec: Int,
        newStats: Map<String, QuestionStat>,
    ) {
        studyDao.upsertStats(
            // Question IDs are "<chapterId>_<suffix>", also in tests that mix several chapters.
            newStats.map { (id, s) -> QuestionStatEntity(id, id.substringBeforeLast('_'), s.attempts, s.correct, s.lastCorrect, s.lastAnsweredAt) },
        )
        studyDao.insertPracticeResult(
            PracticeResultEntity(
                id = UUID.randomUUID().toString(),
                subjectId = subjectId,
                chapterId = chapterId,
                mode = mode.name,
                total = score.total,
                correct = score.correct,
                incorrect = score.incorrect,
                unanswered = score.unanswered,
                durationSec = durationSec,
                completedAt = System.currentTimeMillis(),
            ),
        )
        // Upload in the background; Firestore queues the write while offline.
        appScope.launch { syncPending() }
    }

    override suspend fun syncPending(): Int = syncMutex.withLock {
        val uid = authRepository.currentUid ?: return 0
        var uploaded = 0
        for (r in studyDao.unsyncedResults()) {
            if (r.total < 1 || r.total > 200) { studyDao.markSynced(r.id); continue } // outside rule limits
            val data = PracticeSync.toFirestore(r) + mapOf("syncedAt" to FieldValue.serverTimestamp())
            try {
                db.collection("users").document(uid).collection("practice_results").document(r.id).set(data).await()
                studyDao.markSynced(r.id)
                uploaded++
            } catch (e: FirebaseFirestoreException) {
                // Results are create-only: PERMISSION_DENIED means it was already uploaded (or can never be).
                if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) studyDao.markSynced(r.id) else break
            } catch (e: Exception) {
                break // offline or transient; retry later
            }
        }
        uploaded
    }

    override fun observeDraft(questionId: String): Flow<String> =
        studyDao.observeDraft(questionId).map { it?.text.orEmpty() }

    override suspend fun saveDraft(questionId: String, text: String) {
        studyDao.upsertDraft(WrittenDraftEntity(questionId, text.take(20_000), System.currentTimeMillis()))
    }

    override suspend fun clearAll() {
        studyDao.clearBundles()
        studyDao.clearStats()
        studyDao.clearResults()
        studyDao.clearDrafts()
        studyDao.clearExamDrafts()
        studyDao.clearTutorMessages()
    }
}

/** Maps a local practice result to the fields allowed by firestore.rules (validPractice). */
object PracticeSync {
    fun toFirestore(r: PracticeResultEntity): Map<String, Any> = mapOf(
        "subjectId" to r.subjectId,
        "chapterId" to r.chapterId,
        "total" to r.total,
        "correct" to r.correct,
        "incorrect" to r.incorrect,
        "unanswered" to r.unanswered,
        "durationSec" to r.durationSec.coerceIn(0, 86_400),
        "completedAt" to Timestamp(Date(r.completedAt)),
        "verified" to false,
        "source" to "offline_practice",
        "clientAttemptId" to r.id,
    )
}
