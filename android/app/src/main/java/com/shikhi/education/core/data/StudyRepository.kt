package com.shikhi.education.core.data

import com.google.firebase.firestore.FirebaseFirestore
import com.shikhi.education.core.database.BundleEntity
import com.shikhi.education.core.database.CurriculumDao
import com.shikhi.education.core.database.PracticeResultEntity
import com.shikhi.education.core.database.QuestionStatEntity
import com.shikhi.education.core.database.StudyDao
import com.shikhi.education.core.database.WrittenDraftEntity
import com.shikhi.education.core.model.ChapterBundle
import com.shikhi.education.core.practice.PracticeMode
import com.shikhi.education.core.practice.PracticeScore
import com.shikhi.education.core.practice.QuestionStat
import kotlinx.coroutines.flow.Flow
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
    suspend fun clearAll()
}

@Singleton
class DefaultStudyRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val studyDao: StudyDao,
    private val curriculumDao: CurriculumDao,
) : StudyRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private fun decode(entity: BundleEntity?): ChapterBundle? =
        entity?.let { runCatching { json.decodeFromString(ChapterBundle.serializer(), it.json) }.getOrNull() }

    override fun observeBundle(chapterId: String): Flow<ChapterBundle?> =
        studyDao.observeBundle(chapterId).map(::decode)

    override suspend fun bundle(chapterId: String): ChapterBundle? = decode(studyDao.bundle(chapterId))

    override suspend fun refreshBundle(chapterId: String): Result<Boolean> = runCatching {
        val expected = curriculumDao.chapter(chapterId)?.bundleVersion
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
            newStats.map { (id, s) -> QuestionStatEntity(id, chapterId, s.attempts, s.correct, s.lastCorrect, s.lastAnsweredAt) },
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
    }
}
