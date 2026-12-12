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
    val cachedAt: Long,
)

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

fun Chapter.toEntity(now: Long) = ChapterEntity(id, subjectId, number, title.bn, title.en, order, now)
fun ChapterEntity.toModel() = Chapter(id, subjectId, number, LocalizedText(titleBn, titleEn), sortOrder)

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
}

@Database(
    entities = [SubjectEntity::class, ChapterEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class ShikhiDatabase : RoomDatabase() {
    abstract fun curriculumDao(): CurriculumDao
}
