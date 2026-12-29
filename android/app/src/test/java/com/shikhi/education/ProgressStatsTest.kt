package com.shikhi.education

import com.shikhi.education.core.exam.ExamCalendar
import com.shikhi.education.core.stats.Activity
import com.shikhi.education.core.stats.Insight
import com.shikhi.education.core.stats.Period
import com.shikhi.education.core.stats.ProgressStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressStatsTest {
    private val now = ExamCalendar.dayStart(20_800) + 12 * 3_600_000L
    private fun act(daysAgo: Int, correct: Int, incorrect: Int, subject: String = "math") = Activity(
        now - daysAgo * 86_400_000L, subject, subject, correct + incorrect, correct, incorrect, correct.toDouble(), (correct + incorrect).toDouble(), 60, false,
    )

    @Test fun `summary and accuracy`() {
        val s = ProgressStats.summarize(listOf(act(0, 6, 4), act(0, 9, 1)))
        assertEquals(20, s.questions)
        assertEquals(75.0, s.accuracy!!, 1e-9)
        assertNull(ProgressStats.summarize(emptyList()).accuracy)
    }

    @Test fun `period filters`() {
        val items = listOf(act(0, 1, 0), act(1, 1, 0), act(6, 1, 0), act(7, 1, 0), act(29, 1, 0), act(30, 1, 0))
        fun n(p: Period) = ProgressStats.filter(items, p, now).size
        assertEquals(listOf(1, 1, 3, 5, 6), listOf(n(Period.TODAY), n(Period.YESTERDAY), n(Period.WEEK), n(Period.MONTH_30), n(Period.ALL)))
    }

    @Test fun `streak counts back from today or yesterday`() {
        assertEquals(0, ProgressStats.streak(emptyList(), now))
        assertEquals(3, ProgressStats.streak(listOf(act(0, 1, 0), act(1, 1, 0), act(2, 1, 0), act(4, 1, 0)), now))
        assertEquals(2, ProgressStats.streak(listOf(act(1, 1, 0), act(2, 1, 0)), now))
        assertEquals(0, ProgressStats.streak(listOf(act(2, 1, 0)), now))
    }

    @Test fun `daily series has one entry per day, oldest first`() {
        val d = ProgressStats.daily(listOf(act(0, 3, 1), act(6, 2, 0)), 7, now)
        assertEquals(7, d.size)
        assertEquals(2, d.first().second.questions)
        assertEquals(4, d.last().second.questions)
    }

    @Test fun `insights need enough data`() {
        assertTrue(ProgressStats.insights(listOf(act(0, 3, 1), act(8, 1, 3)), now).isEmpty())
        val i = ProgressStats.insights(listOf(act(1, 9, 1), act(9, 5, 5), act(1, 4, 8, "physics")), now)
        assertTrue(Insight.SubjectChange("math", 40) in i)
        assertTrue(i.any { it is Insight.Strongest && it.subjectId == "math" })
        assertTrue(Insight.NeedsPractice("physics", 33) in i)
    }
}
