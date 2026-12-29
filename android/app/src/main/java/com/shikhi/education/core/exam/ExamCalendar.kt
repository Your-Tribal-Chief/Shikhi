package com.shikhi.education.core.exam

import java.util.Calendar
import java.util.TimeZone

/**
 * Exam days, weeks and leaderboard IDs in Bangladesh time (UTC+6, no daylight saving).
 * Must match scripts/exams/papers.mjs and boardsFor() in firestore.rules.
 */
object ExamCalendar {
    private const val DAY_MS = 86_400_000L
    private const val OFFSET_MS = 6 * 3_600_000L

    fun dayOf(ms: Long): Long = Math.floorDiv(ms + OFFSET_MS, DAY_MS)

    /** Weeks start on Saturday. */
    fun weekOf(day: Long): Long = Math.floorDiv(day + 5, 7L)
    fun dayStart(day: Long): Long = day * DAY_MS - OFFSET_MS
    fun weekStartDay(week: Long): Long = week * 7 - 5

    fun monthKey(ms: Long): Int {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = ms + OFFSET_MS }
        return c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH) + 1
    }

    fun dailyExamId(ms: Long, classLevel: Int) = "d${dayOf(ms)}_c$classLevel"
    fun weeklyExamId(ms: Long, classLevel: Int) = "w${weekOf(dayOf(ms))}_c$classLevel"

    enum class Board { DAY, WEEK, MONTH, ALL }

    fun boardId(board: Board, classLevel: Int, ms: Long): String = "c${classLevel}_" + when (board) {
        Board.ALL -> "all"
        Board.DAY -> "d${dayOf(ms)}"
        Board.WEEK -> "w${weekOf(dayOf(ms))}"
        Board.MONTH -> "m${monthKey(ms)}"
    }

    fun boardsFor(classLevel: Int, submittedAt: Long, examId: String): List<String> =
        Board.entries.map { boardId(it, classLevel, submittedAt) } + "x_$examId"
}
