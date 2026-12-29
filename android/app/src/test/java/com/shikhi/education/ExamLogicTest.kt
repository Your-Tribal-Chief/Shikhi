package com.shikhi.education

import com.shikhi.education.core.exam.ExamCalendar
import com.shikhi.education.core.exam.ExamGrading
import com.shikhi.education.core.exam.ExamPaper
import com.shikhi.education.core.exam.ExamQuestion
import com.shikhi.education.core.model.LocalizedText
import com.shikhi.education.core.model.McqOption
import com.shikhi.education.core.model.Text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamLogicTest {
    // 2026-12-31T23:59:59+06:00 and one second later
    private val newYearEve = 1798739999000L
    private val newYear = 1798740000000L

    @Test fun `days weeks and months follow Bangladesh time`() {
        val d = ExamCalendar.dayOf(newYear)
        assertEquals(d - 1, ExamCalendar.dayOf(newYearEve))
        assertEquals(newYear, ExamCalendar.dayStart(d))
        assertEquals(202612, ExamCalendar.monthKey(newYearEve))
        assertEquals(202701, ExamCalendar.monthKey(newYear))
        // Friday 1 January 2027 still belongs to the week that began on Saturday 26 December.
        assertEquals(ExamCalendar.weekOf(d), ExamCalendar.weekOf(ExamCalendar.weekStartDay(ExamCalendar.weekOf(d))))
        assertEquals(ExamCalendar.weekOf(d) + 1, ExamCalendar.weekOf(d + 1))
        assertEquals(d - 6, ExamCalendar.weekStartDay(ExamCalendar.weekOf(d)))
    }

    @Test fun `board ids`() {
        val d = ExamCalendar.dayOf(newYear)
        assertEquals(
            listOf("c10_d$d", "c10_w${ExamCalendar.weekOf(d)}", "c10_m202701", "c10_all", "x_d1_c10"),
            ExamCalendar.boardsFor(10, newYear, "d1_c10"),
        )
    }

    @Test fun `score matches the security rules`() {
        val slots = (1..25).map { "s%02d".format(it) }
        val key = slots.associateWith { "b" }
        val given = slots.take(23).mapIndexed { i, s -> s to if (i < 20) "b" else "a" }.toMap()
        assertEquals(ExamGrading.Score(20, 3, 2, 20.0), ExamGrading.score(slots, given, key, 1.0, 0.0))
        assertEquals(19.25, ExamGrading.score(slots, given, key, 1.0, 0.25).obtained, 0.0)
        assertEquals(0.0, ExamGrading.score(slots, mapOf("s01" to "a"), key, 1.0, 1.0).obtained, 0.0)
        assertEquals(20L, ExamGrading.number(20.0))
        assertEquals(19.25, ExamGrading.number(19.25))
    }

    @Test fun `paper order is stable for one student and differs between students`() {
        val paper = ExamPaper(
            "d1_c5", "daily", LocalizedText("x"), 5, "c05_math",
            (1..10).map { i -> ExamQuestion("s$i", Text("q$i"), listOf("a", "b", "c", "d").map { McqOption(it, Text(it)) }, null) },
            600, 1.0, 0.0, 0, 1, 1,
        )
        assertEquals(paper.session("u1"), paper.session("u1"))
        assertNotEquals(paper.session("u1").map { it.mcq.id }, paper.session("u2").map { it.mcq.id })
        assertTrue(paper.session("u1").all { it.displayOrder.toSet() == setOf("a", "b", "c", "d") && it.mcq.correctOption.isEmpty() })
    }
}
