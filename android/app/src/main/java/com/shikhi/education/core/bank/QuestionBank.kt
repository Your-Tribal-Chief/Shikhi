package com.shikhi.education.core.bank

import android.content.Context
import com.shikhi.education.core.data.FirestoreMappers
import com.shikhi.education.core.model.LocalizedText
import com.shikhi.education.core.model.Mcq
import com.shikhi.education.core.model.McqOption
import com.shikhi.education.core.model.Subject
import com.shikhi.education.core.model.Text
import com.shikhi.education.core.model.Topic
import com.shikhi.education.core.model.WrittenPart
import com.shikhi.education.core.model.WrittenQuestion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BankOption(val key: String, val bn: String, val en: String? = null)

@Serializable
data class BankQuestion(
    val id: String,
    val text: Text,
    val options: List<BankOption>,
    val correctOption: String,
    val explanation: Text? = null,
    val difficulty: String = "medium",
    val topic: String? = null,
) {
    fun toMcq(origin: String, topicName: String?) = Mcq(
        id = id,
        text = text,
        options = options.map { McqOption(it.key, Text(it.bn, it.en)) },
        correctOption = correctOption,
        explanation = explanation,
        difficulty = difficulty,
        topic = topic ?: topicName,
        origin = origin,
    )
}

@Serializable
data class BankSet(
    val id: String,
    val title: Text,
    /** True when the set belongs to a chapter that was checked against the NCTB textbook. */
    val official: Boolean = false,
    val order: Int = 0,
    val count: Int = 0,
    val questions: List<BankQuestion> = emptyList(),
)

@Serializable
private data class BankFile(val subjectId: String, val sets: List<BankSet>)

@Serializable
private data class DraftPart(val label: String, val marks: Double, val text: Text, val answer: Text? = null)

@Serializable
private data class DraftWritten(
    val id: String,
    val qType: String,
    val marks: Double,
    val question: Text,
    val stimulus: Text? = null,
    val parts: List<DraftPart>? = null,
    val modelAnswer: Text? = null,
)

@Serializable
private data class DraftFile(
    val mcq: List<BankQuestion> = emptyList(),
    val written: List<DraftWritten> = emptyList(),
    val topics: List<Topic> = emptyList(),
)

data class DraftContent(val mcq: List<Mcq>, val written: List<WrittenQuestion>, val topics: List<Topic>)

@Serializable
private data class SubjectFile(val subjects: List<SubjectSeed>)

@Serializable
private data class SubjectSeed(
    val id: String,
    val name: Text,
    val code: String? = null,
    val classLevels: List<Int>,
    val groups: List<String> = emptyList(),
    val order: Int = 0,
)

/** Question sets and subject names bundled in the APK, so practice works without a connection. */
@Singleton
class QuestionBank @Inject constructor(@ApplicationContext private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun read(path: String): String? =
        runCatching { context.assets.open(path).bufferedReader().use { it.readText() } }.getOrNull()

    private val index: Map<String, List<BankSet>> by lazy {
        read("bank/index.json")?.let { json.decodeFromString<Map<String, List<BankSet>>>(it) }.orEmpty()
    }

    private val seedSubjects: List<Subject> by lazy {
        read("subjects.json")?.let { json.decodeFromString<SubjectFile>(it) }?.subjects.orEmpty().map {
            Subject(it.id, LocalizedText(it.name.bn, it.name.en), it.code, it.classLevels, it.groups, it.order)
        }
    }

    private val cache = object : LinkedHashMap<String, List<BankSet>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<BankSet>>?) = size > 6
    }

    fun subjects(classLevel: Int): List<Subject> = seedSubjects.filter { classLevel in it.classLevels }

    fun subjectName(id: String): LocalizedText? = seedSubjects.firstOrNull { it.id == id }?.name

    fun sets(subjectId: String): List<BankSet> = index[subjectId].orEmpty()

    fun questionCount(subjectId: String): Int = sets(subjectId).sumOf { it.count }

    fun subjectOf(setId: String): String? = index.entries.firstOrNull { (_, sets) -> sets.any { it.id == setId } }?.key

    private suspend fun load(subjectId: String): List<BankSet> = withContext(Dispatchers.IO) {
        synchronized(cache) {
            cache.getOrPut(subjectId) {
                read("bank/$subjectId.json")?.let { json.decodeFromString<BankFile>(it) }?.sets.orEmpty()
            }
        }
    }

    suspend fun questions(setId: String): List<Mcq> {
        val subject = subjectOf(setId) ?: return emptyList()
        val set = load(subject).firstOrNull { it.id == setId } ?: return emptyList()
        return set.questions.map { it.toMcq(FirestoreMappers.ORIGIN_COMPUTED, set.title.bn) }
    }

    suspend fun allQuestions(subjectId: String): List<Mcq> =
        load(subjectId).flatMap { set -> set.questions.map { it.toMcq(FirestoreMappers.ORIGIN_COMPUTED, set.title.bn) } }

    /** Drafts that no human has reviewed yet. Shown only when the user turns them on. */
    suspend fun drafts(chapterId: String): DraftContent? = withContext(Dispatchers.IO) {
        val file = read("drafts/$chapterId.json")?.let { json.decodeFromString<DraftFile>(it) } ?: return@withContext null
        DraftContent(
            mcq = file.mcq.map { it.toMcq(FirestoreMappers.ORIGIN_DRAFT, null) },
            written = file.written.map { w ->
                WrittenQuestion(
                    id = w.id, qType = w.qType, marks = w.marks, question = w.question, stimulus = w.stimulus,
                    parts = w.parts?.map { WrittenPart(it.label, it.marks, it.text, it.answer) },
                    modelAnswer = w.modelAnswer, draft = true,
                )
            },
            topics = file.topics.map { it.copy(draft = true) },
        )
    }
}
