package com.shikhi.education.core.exam

import com.google.firebase.Timestamp
import com.shikhi.education.core.data.FirestoreMappers
import com.shikhi.education.core.model.LocalizedText
import com.shikhi.education.core.model.Mcq
import com.shikhi.education.core.model.McqOption
import com.shikhi.education.core.model.Text
import com.shikhi.education.core.practice.SessionQuestion
import kotlin.random.Random

data class ExamQuestion(val slot: String, val text: Text, val options: List<McqOption>, val topic: String?)

data class ExamPaper(
    val id: String,
    val type: String,
    val title: LocalizedText,
    val classLevel: Int,
    val subjectId: String,
    val questions: List<ExamQuestion>,
    val durationSec: Int,
    val marksPerQuestion: Double,
    val negativeMark: Double,
    val opensAt: Long,
    val closesAt: Long,
    val releaseAt: Long,
) {
    /** Fixed, per-student order of questions and options (same after reopening the app). */
    fun session(uid: String): List<SessionQuestion> {
        val random = Random("$uid:$id".hashCode())
        return questions.shuffled(random).map { q ->
            SessionQuestion(
                Mcq(id = q.slot, text = q.text, options = q.options, correctOption = "", topic = q.topic, origin = FirestoreMappers.ORIGIN_COMPUTED),
                q.options.map { it.key }.shuffled(random),
            )
        }
    }
}

data class ExamAttempt(val status: String, val startedAt: Long, val submittedAt: Long?, val answers: Map<String, String>) {
    val submitted: Boolean get() = status == "submitted"
}

data class ExamKey(val answers: Map<String, String>, val explanations: Map<String, Text>)

data class ExamResult(
    val examId: String,
    val type: String,
    val title: LocalizedText,
    val classLevel: Int,
    val subjectId: String,
    val total: Int,
    val correct: Int,
    val incorrect: Int,
    val unanswered: Int,
    val obtained: Double,
    val totalMarks: Double,
    val durationSec: Int,
    val submittedAt: Long,
)

data class ExamOverview(val paper: ExamPaper?, val attempt: ExamAttempt?, val result: ExamResult?)

data class LeaderboardEntry(val uid: String, val displayName: String, val points: Double, val possible: Double, val exams: Int)

/** Pure scoring; firestore.rules recomputes exactly this before accepting a result. */
object ExamGrading {
    data class Score(val correct: Int, val incorrect: Int, val unanswered: Int, val obtained: Double)

    fun score(slots: List<String>, answers: Map<String, String>, key: Map<String, String>, marks: Double, negative: Double): Score {
        val correct = slots.count { answers[it] != null && answers[it] == key[it] }
        val answered = answers.size
        val raw = correct * marks - (answered - correct) * negative
        return Score(correct, answered - correct, slots.size - answered, raw.coerceAtLeast(0.0))
    }

    /** Whole numbers are stored as integers so they compare equal to the integers in the rules. */
    fun number(v: Double): Number = if (v % 1.0 == 0.0) v.toLong() else v
}

object ExamMappers {
    private fun millis(v: Any?): Long? = (v as? Timestamp)?.toDate()?.time
    private fun text(v: Any?): Text? = FirestoreMappers.localized(v)?.let { Text(it.bn, it.en) }

    fun paper(id: String, d: Map<String, Any?>): ExamPaper? {
        val questions = (d["questions"] as? List<*>).orEmpty().mapNotNull { raw ->
            val m = raw as? Map<*, *> ?: return@mapNotNull null
            val options = (m["options"] as? List<*>).orEmpty().mapNotNull { o ->
                val om = o as? Map<*, *> ?: return@mapNotNull null
                McqOption(om["key"] as? String ?: return@mapNotNull null, text(om) ?: return@mapNotNull null)
            }
            ExamQuestion(m["slot"] as? String ?: return@mapNotNull null, text(m["text"]) ?: return@mapNotNull null, options, m["topic"] as? String)
        }
        if (questions.isEmpty()) return null
        return ExamPaper(
            id = id,
            type = d["type"] as? String ?: return null,
            title = FirestoreMappers.localized(d["title"]) ?: return null,
            classLevel = (d["classLevel"] as? Number)?.toInt() ?: return null,
            subjectId = d["subjectId"] as? String ?: return null,
            questions = questions,
            durationSec = (d["durationSec"] as? Number)?.toInt() ?: return null,
            marksPerQuestion = (d["marksPerQuestion"] as? Number)?.toDouble() ?: 1.0,
            negativeMark = (d["negativeMark"] as? Number)?.toDouble() ?: 0.0,
            opensAt = millis(d["opensAt"]) ?: return null,
            closesAt = millis(d["closesAt"]) ?: return null,
            releaseAt = millis(d["releaseAt"]) ?: return null,
        )
    }

    fun attempt(d: Map<String, Any?>): ExamAttempt? {
        return ExamAttempt(
            status = d["status"] as? String ?: return null,
            startedAt = millis(d["startedAt"]) ?: return null,
            submittedAt = millis(d["submittedAt"]),
            answers = (d["answers"] as? Map<*, *>).orEmpty().entries.associate { it.key.toString() to it.value.toString() },
        )
    }

    fun key(d: Map<String, Any?>): ExamKey = ExamKey(
        answers = (d["answers"] as? Map<*, *>).orEmpty().entries.associate { it.key.toString() to it.value.toString() },
        explanations = (d["explanations"] as? Map<*, *>).orEmpty().entries
            .mapNotNull { e -> text(e.value)?.let { e.key.toString() to it } }.toMap(),
    )

    fun result(d: Map<String, Any?>): ExamResult? {
        fun int(k: String) = (d[k] as? Number)?.toInt() ?: 0
        fun dbl(k: String) = (d[k] as? Number)?.toDouble() ?: 0.0
        return ExamResult(
            examId = d["examId"] as? String ?: return null,
            type = d["type"] as? String ?: "",
            title = FirestoreMappers.localized(d["title"]) ?: return null,
            classLevel = int("classLevel"), subjectId = d["subjectId"] as? String ?: "",
            total = int("total"), correct = int("correct"), incorrect = int("incorrect"), unanswered = int("unanswered"),
            obtained = dbl("obtained"), totalMarks = dbl("totalMarks"), durationSec = int("durationSec"),
            submittedAt = millis(d["submittedAt"]) ?: return null,
        )
    }

    fun entry(uid: String, d: Map<String, Any?>) = LeaderboardEntry(
        uid = uid,
        displayName = d["displayName"] as? String ?: "—",
        points = (d["points"] as? Number)?.toDouble() ?: 0.0,
        possible = (d["possible"] as? Number)?.toDouble() ?: 0.0,
        exams = (d["exams"] as? Number)?.toInt() ?: 0,
    )
}
