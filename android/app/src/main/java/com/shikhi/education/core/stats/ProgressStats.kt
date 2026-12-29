package com.shikhi.education.core.stats

import com.shikhi.education.core.exam.ExamCalendar
import kotlin.math.roundToInt

/** One finished exam or practice session. */
data class Activity(
    val at: Long,
    val subjectId: String,
    val title: String,
    val total: Int,
    val correct: Int,
    val incorrect: Int,
    val obtained: Double,
    val totalMarks: Double,
    val durationSec: Int,
    /** True for ranked exams whose score was checked by the server. */
    val verified: Boolean,
)

data class Summary(
    val sessions: Int,
    val questions: Int,
    val correct: Int,
    val incorrect: Int,
    val obtained: Double,
    val totalMarks: Double,
    val studySec: Int,
) {
    /** Accuracy over answered questions, or null when nothing was answered. */
    val accuracy: Double? get() = if (correct + incorrect == 0) null else correct * 100.0 / (correct + incorrect)
    val averagePercent: Double? get() = if (totalMarks <= 0) null else obtained * 100.0 / totalMarks
}

enum class Period { TODAY, YESTERDAY, WEEK, MONTH_30, THIS_MONTH, ALL }

sealed interface Insight {
    data class SubjectChange(val subjectId: String, val points: Int) : Insight
    data class Strongest(val subjectId: String, val accuracy: Int) : Insight
    data class NeedsPractice(val subjectId: String, val accuracy: Int) : Insight
    data class OverallChange(val points: Int) : Insight
}

/** Pure statistics over real activity. Returns nothing rather than guessing when data is thin. */
object ProgressStats {
    /** Fewest answered questions before a comparison is considered meaningful. */
    const val MIN_ANSWERS = 10

    fun summarize(items: List<Activity>) = Summary(
        sessions = items.size,
        questions = items.sumOf { it.total },
        correct = items.sumOf { it.correct },
        incorrect = items.sumOf { it.incorrect },
        obtained = items.sumOf { it.obtained },
        totalMarks = items.sumOf { it.totalMarks },
        studySec = items.sumOf { it.durationSec },
    )

    fun filter(items: List<Activity>, period: Period, now: Long): List<Activity> {
        val today = ExamCalendar.dayOf(now)
        return items.filter { a ->
            val day = ExamCalendar.dayOf(a.at)
            when (period) {
                Period.TODAY -> day == today
                Period.YESTERDAY -> day == today - 1
                Period.WEEK -> day in (today - 6)..today
                Period.MONTH_30 -> day in (today - 29)..today
                Period.THIS_MONTH -> ExamCalendar.monthKey(a.at) == ExamCalendar.monthKey(now)
                Period.ALL -> true
            }
        }
    }

    /** Consecutive active days ending today, or yesterday if today has no activity yet. */
    fun streak(items: List<Activity>, now: Long): Int {
        val days = items.map { ExamCalendar.dayOf(it.at) }.toSet()
        var day = ExamCalendar.dayOf(now)
        if (day !in days) day--
        var n = 0
        while (day in days) { n++; day-- }
        return n
    }

    /** (epoch day, summary) for the last [count] days, oldest first. */
    fun daily(items: List<Activity>, count: Int, now: Long): List<Pair<Long, Summary>> {
        val today = ExamCalendar.dayOf(now)
        val byDay = items.groupBy { ExamCalendar.dayOf(it.at) }
        return ((today - count + 1)..today).map { it to summarize(byDay[it].orEmpty()) }
    }

    fun bySubject(items: List<Activity>): List<Pair<String, Summary>> =
        items.groupBy { it.subjectId }.map { it.key to summarize(it.value) }.sortedByDescending { it.second.questions }

    fun insights(items: List<Activity>, now: Long): List<Insight> {
        val today = ExamCalendar.dayOf(now)
        val current = items.filter { ExamCalendar.dayOf(it.at) in (today - 6)..today }
        val previous = items.filter { ExamCalendar.dayOf(it.at) in (today - 13)..(today - 7) }
        fun accuracy(list: List<Activity>): Double? = summarize(list).let { if (it.correct + it.incorrect < MIN_ANSWERS) null else it.accuracy }
        val out = mutableListOf<Insight>()
        accuracy(current)?.let { c -> accuracy(previous)?.let { p -> (c - p).roundToInt().takeIf { it != 0 }?.let { out += Insight.OverallChange(it) } } }
        current.map { it.subjectId }.distinct().forEach { s ->
            val c = accuracy(current.filter { it.subjectId == s })
            val p = accuracy(previous.filter { it.subjectId == s })
            if (c != null && p != null && (c - p).roundToInt() != 0) out += Insight.SubjectChange(s, (c - p).roundToInt())
        }
        val ranked = bySubject(items).mapNotNull { (s, sum) -> if (sum.correct + sum.incorrect < MIN_ANSWERS) null else s to sum.accuracy!! }
            .sortedByDescending { it.second }
        if (ranked.size >= 2) out += Insight.Strongest(ranked.first().first, ranked.first().second.roundToInt())
        ranked.lastOrNull()?.takeIf { it.second < 60 }?.let { out += Insight.NeedsPractice(it.first, it.second.roundToInt()) }
        return out
    }
}
