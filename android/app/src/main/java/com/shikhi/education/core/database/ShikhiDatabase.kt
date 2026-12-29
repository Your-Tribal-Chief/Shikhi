package com.shikhi.education.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.shikhi.education.core.model.Chapter
import com.shikhi.education.core.model.LocalizedText
import com.shikhi.education.core.model.Subject
import kotlinx.coroutines.flow.Flow

/**
 * Lists are stored as comma-wrapped strings (",9,10,") so a class can be matched with LIKE.
 */
@Entity(tableName = "subjects", primaryKeys = ["id"])
data class SubjectEntity(
    val id: String,
    val nameBn: String,
    val nameEn: String?,
    val code: String?,
    val classLevelsCsv: String,
    val groupsCsv: String,
    val sortOrder: Int,
    val icon: String?,
    val cachedAt: Long,
)

@Entity(tableName = "chapters", primaryKeys = ["id"])
data class ChapterEntity(
    val id: String,
    val subjectId: String,
    val number: Int,
    val titleBn: String,
    val titleEn: String?,
    val sortOrder: Int,
    val bundleVersion: String?,
    val mcqCount: Int,
    val writtenCount: Int,
    val cachedAt: Long,
)

/** Cached chapter bundle JSON (kotlinx.serialization of ChapterBundle). */
@Entity(tableName = "bundles", primaryKeys = ["chapterId"])
data class BundleEntity(val chapterId: String, val version: String, val json: String, val cachedAt: Long)

@Entity(tableName = "question_stats", primaryKeys = ["questionId"])
data class QuestionStatEntity(
    val questionId: String,
    val chapterId: String,
    val attempts: Int,
    val correct: Int,
    val lastCorrect: Boolean?,
    val lastAnsweredAt: Long,
)

/** Offline practice results. Always unverified; synced later as users/{uid}/practice_results. */
@Entity(tableName = "practice_results", primaryKeys = ["id"])
data class PracticeResultEntity(
    val id: String,
    val subjectId: String,
    val chapterId: String,
    val mode: String,
    val total: Int,
    val correct: Int,
    val incorrect: Int,
    val unanswered: Int,
    val durationSec: Int,
    val completedAt: Long,
    val synced: Boolean = false,
)

/** Answers of a running exam, so nothing is lost if the app is closed. */
@Entity(tableName = "exam_drafts", primaryKeys = ["examId"])
data class ExamDraftEntity(val examId: String, val answersJson: String, val clockOffsetMs: Long)

/** AI tutor conversation; stays on this phone. */
@Entity(tableName = "tutor_messages")
data class TutorMessageEntity(
    @androidx.room.PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: String,
    val createdAt: Long,
)

@Entity(tableName = "written_drafts", primaryKeys = ["questionId"])
data class WrittenDraftEntity(val questionId: String, val text: String, val updatedAt: Long)

fun encodeList(values: List<Any>): String = if (values.isEmpty()) "," else values.joinToString(",", ",", ",")
fun decodeList(csv: String): List<String> = csv.split(',').filter { it.isNotBlank() }

fun Subject.toEntity(now: Long) = SubjectEntity(
    id = id,
    nameBn = name.bn,
    nameEn = name.en,
    code = code,
    classLevelsCsv = encodeList(classLevels),
    groupsCsv = encodeList(groups),
    sortOrder = order,
    icon = icon,
    cachedAt = now,
)

fun SubjectEntity.toModel() = Subject(
    id = id,
    name = LocalizedText(nameBn, nameEn),
    code = code,
    classLevels = decodeList(classLevelsCsv).mapNotNull { it.toIntOrNull() },
    groups = decodeList(groupsCsv),
    order = sortOrder,
    icon = icon,
)

fun Chapter.toEntity(now: Long) =
    ChapterEntity(id, subjectId, number, title.bn, title.en, order, bundleVersion, mcqCount, writtenCount, now)
fun ChapterEntity.toModel() =
    Chapter(id, subjectId, number, LocalizedText(titleBn, titleEn), sortOrder, bundleVersion, mcqCount, writtenCount)

@Dao
interface CurriculumDao {
    @Query("SELECT * FROM subjects WHERE classLevelsCsv LIKE '%,' || :classLevel || ',%' ORDER BY sortOrder, id")
    fun observeSubjectsForClass(classLevel: Int): Flow<List<SubjectEntity>>

    @Query("SELECT id FROM subjects WHERE classLevelsCsv LIKE '%,' || :classLevel || ',%'")
    suspend fun subjectIdsForClass(classLevel: Int): List<String>

    @Upsert
    suspend fun upsertSubjects(items: List<SubjectEntity>)

    @Query("DELETE FROM subjects WHERE id IN (:ids)")
    suspend fun deleteSubjects(ids: List<String>)

    @Transaction
    suspend fun replaceSubjectsForClass(classLevel: Int, fresh: List<SubjectEntity>) {
        val freshIds = fresh.map { it.id }.toSet()
        val stale = subjectIdsForClass(classLevel).filterNot { it in freshIds }
        if (stale.isNotEmpty()) deleteSubjects(stale)
        upsertSubjects(fresh)
    }

    @Query("SELECT * FROM chapters WHERE subjectId = :subjectId ORDER BY sortOrder, number")
    fun observeChapters(subjectId: String): Flow<List<ChapterEntity>>

    @Query("DELETE FROM chapters WHERE subjectId = :subjectId")
    suspend fun deleteChaptersOf(subjectId: String)

    @Upsert
    suspend fun upsertChapters(items: List<ChapterEntity>)

    @Transaction
    suspend fun replaceChapters(subjectId: String, fresh: List<ChapterEntity>) {
        deleteChaptersOf(subjectId)
        upsertChapters(fresh)
    }

    @Query("DELETE FROM subjects")
    suspend fun clearSubjects()

    @Query("DELETE FROM chapters")
    suspend fun clearChapters()

    @Query("SELECT * FROM chapters WHERE id = :chapterId")
    suspend fun chapter(chapterId: String): ChapterEntity?
}

@Dao
interface StudyDao {
    @Query("SELECT * FROM bundles WHERE chapterId = :chapterId")
    fun observeBundle(chapterId: String): Flow<BundleEntity?>

    @Query("SELECT * FROM bundles WHERE chapterId = :chapterId")
    suspend fun bundle(chapterId: String): BundleEntity?

    @Upsert
    suspend fun upsertBundle(bundle: BundleEntity)

    @Query("SELECT * FROM question_stats WHERE chapterId = :chapterId")
    suspend fun statsForChapter(chapterId: String): List<QuestionStatEntity>

    @Upsert
    suspend fun upsertStats(stats: List<QuestionStatEntity>)

    @Upsert
    suspend fun insertPracticeResult(result: PracticeResultEntity)

    @Query("SELECT * FROM practice_results ORDER BY completedAt DESC")
    fun observeResults(): Flow<List<PracticeResultEntity>>

    @Query("SELECT * FROM question_stats")
    suspend fun allStats(): List<QuestionStatEntity>

    @Query("SELECT * FROM exam_drafts WHERE examId = :examId")
    suspend fun examDraft(examId: String): ExamDraftEntity?

    @Upsert
    suspend fun upsertExamDraft(draft: ExamDraftEntity)

    @Query("DELETE FROM exam_drafts")
    suspend fun clearExamDrafts()

    @Query("SELECT * FROM tutor_messages ORDER BY id")
    fun observeTutorMessages(): Flow<List<TutorMessageEntity>>

    @Query("SELECT * FROM tutor_messages ORDER BY id DESC LIMIT :limit")
    suspend fun recentTutorMessages(limit: Int): List<TutorMessageEntity>

    @androidx.room.Insert
    suspend fun insertTutorMessage(message: TutorMessageEntity): Long

    @Query("DELETE FROM tutor_messages")
    suspend fun clearTutorMessages()

    @Query("SELECT * FROM practice_results WHERE synced = 0 ORDER BY completedAt LIMIT 50")
    suspend fun unsyncedResults(): List<PracticeResultEntity>

    @Query("UPDATE practice_results SET synced = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("SELECT * FROM practice_results WHERE chapterId = :chapterId ORDER BY completedAt DESC LIMIT :limit")
    suspend fun recentResults(chapterId: String, limit: Int): List<PracticeResultEntity>

    @Query("SELECT * FROM written_drafts WHERE questionId = :questionId")
    fun observeDraft(questionId: String): Flow<WrittenDraftEntity?>

    @Upsert
    suspend fun upsertDraft(draft: WrittenDraftEntity)

    @Query("DELETE FROM bundles")
    suspend fun clearBundles()

    @Query("DELETE FROM question_stats")
    suspend fun clearStats()

    @Query("DELETE FROM practice_results")
    suspend fun clearResults()

    @Query("DELETE FROM written_drafts")
    suspend fun clearDrafts()
}

@Database(
    entities = [
        SubjectEntity::class, ChapterEntity::class, BundleEntity::class, QuestionStatEntity::class,
        PracticeResultEntity::class, WrittenDraftEntity::class, ExamDraftEntity::class, TutorMessageEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class ShikhiDatabase : RoomDatabase() {
    abstract fun curriculumDao(): CurriculumDao
    abstract fun studyDao(): StudyDao
}
