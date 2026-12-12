package com.shikhi.education.core.data

import com.google.firebase.firestore.FirebaseFirestore
import com.shikhi.education.core.common.Curriculum
import com.shikhi.education.core.database.CurriculumDao
import com.shikhi.education.core.database.toEntity
import com.shikhi.education.core.database.toModel
import com.shikhi.education.core.model.Chapter
import com.shikhi.education.core.model.StudentGroup
import com.shikhi.education.core.model.Subject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first curriculum access: UI observes Room; refresh() pulls published docs from
 * Firestore (2 equality filters, served by single-field index merging) and replaces the cache.
 */
interface CurriculumRepository {
    fun observeSubjects(classLevel: Int, group: StudentGroup?): Flow<List<Subject>>
    suspend fun refreshSubjects(classLevel: Int): Result<Int>
    fun observeChapters(subjectId: String): Flow<List<Chapter>>
    suspend fun refreshChapters(subjectId: String): Result<Int>
    suspend fun clearCache()
}

@Singleton
class DefaultCurriculumRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val dao: CurriculumDao,
) : CurriculumRepository {

    override fun observeSubjects(classLevel: Int, group: StudentGroup?): Flow<List<Subject>> =
        dao.observeSubjectsForClass(classLevel).map { rows ->
            Curriculum.visibleSubjects(rows.map { it.toModel() }, classLevel, group)
        }

    override suspend fun refreshSubjects(classLevel: Int): Result<Int> = runCatching {
        val snapshot = db.collection("subjects")
            .whereArrayContains("classLevels", classLevel)
            .whereEqualTo("status", "published")
            .get()
            .await()
        val now = System.currentTimeMillis()
        val subjects = snapshot.documents.mapNotNull { FirestoreMappers.subjectFromMap(it.id, it.data.orEmpty()) }
        dao.replaceSubjectsForClass(classLevel, subjects.map { it.toEntity(now) })
        subjects.size
    }

    override fun observeChapters(subjectId: String): Flow<List<Chapter>> =
        dao.observeChapters(subjectId).map { rows -> rows.map { it.toModel() } }

    override suspend fun refreshChapters(subjectId: String): Result<Int> = runCatching {
        val snapshot = db.collection("chapters")
            .whereEqualTo("subjectId", subjectId)
            .whereEqualTo("status", "published")
            .get()
            .await()
        val now = System.currentTimeMillis()
        val chapters = snapshot.documents.mapNotNull { FirestoreMappers.chapterFromMap(it.id, it.data.orEmpty()) }
        dao.replaceChapters(subjectId, chapters.map { it.toEntity(now) })
        chapters.size
    }

    override suspend fun clearCache() {
        dao.clearChapters()
        dao.clearSubjects()
    }
}
