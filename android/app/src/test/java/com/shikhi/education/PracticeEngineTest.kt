package com.shikhi.education

import com.shikhi.education.core.model.Mcq
import com.shikhi.education.core.model.McqOption
import com.shikhi.education.core.model.Text
import com.shikhi.education.core.practice.PracticeEngine
import com.shikhi.education.core.practice.PracticeMode
import com.shikhi.education.core.practice.QuestionStat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PracticeEngineTest {
    private fun mcq(i: Int, kind: String = "general") = Mcq(
        id = "q$i",
        text = Text("প্রশ্ন $i"),
        options = listOf("a", "b", "c", "d").map { McqOption(it, Text("$it$i")) },
        correctOption = listOf("a", "b", "c", "d")[i % 4],
        qKind = kind,
    )
    private val bank = (1..40).map { mcq(it, if (it % 10 == 0) "board" else "general") }

    @Test fun `selection returns requested count without duplicates`() {
        val picked = PracticeEngine.select(bank, emptyMap(), PracticeMode.RANDOM, 20, random = Random(1))
        assertEquals(20, picked.size)
        assertEquals(20, picked.map { it.id }.toSet().size)
    }

    @Test fun `count is capped by pool and ALL takes everything`() {
        assertEquals(40, PracticeEngine.select(bank, emptyMap(), PracticeMode.RANDOM, 100).size)
        assertEquals(40, PracticeEngine.select(bank, emptyMap(), PracticeMode.ALL, 5).size)
    }

    @Test fun `different seeds give different selections and orders`() {
        val a = PracticeEngine.buildSession(PracticeEngine.select(bank, emptyMap(), PracticeMode.RANDOM, 20, random = Random(1)), Random(1))
        val b = PracticeEngine.buildSession(PracticeEngine.select(bank, emptyMap(), PracticeMode.RANDOM, 20, random = Random(2)), Random(2))
        assertNotEquals(a.map { it.mcq.id }, b.map { it.mcq.id })
    }

    @Test fun `option shuffling preserves correct answer mapping`() {
        val session = PracticeEngine.buildSession(bank, Random(7))
        var moved = 0
        session.forEach { sq ->
            assertEquals(sq.mcq.options.map { it.key }.toSet(), sq.displayOrder.toSet())
            assertEquals(sq.mcq.correctOption, sq.keyAt(sq.correctDisplayIndex))
            if (sq.displayOrder != listOf("a", "b", "c", "d")) moved++
        }
        assertTrue("options should actually be shuffled", moved > 20)
    }

    @Test fun `modes filter by history`() {
        val stats = mapOf(
            "q1" to QuestionStat(attempts = 1, correct = 0, lastCorrect = false, lastAnsweredAt = 10),
            "q2" to QuestionStat(attempts = 2, correct = 2, lastCorrect = true, lastAnsweredAt = 5),
        )
        assertEquals(38, PracticeEngine.eligible(bank, stats, PracticeMode.NEW).size)
        assertEquals(listOf("q1"), PracticeEngine.eligible(bank, stats, PracticeMode.INCORRECT).map { it.id })
        assertEquals(4, PracticeEngine.eligible(bank, stats, PracticeMode.IMPORTANT).size)
        // Revision prefers the least recently answered question first.
        assertEquals(listOf("q2", "q1"), PracticeEngine.select(bank, stats, PracticeMode.REVISION, 2).map { it.id })
    }

    @Test fun `random mode prefers unseen questions`() {
        // 20 questions seen and answered correctly, 20 unseen.
        val stats = (1..20).associate { "q$it" to QuestionStat(1, 1, true, 1) }
        var unseen = 0
        repeat(200) { seed ->
            unseen += PracticeEngine.select(bank, stats, PracticeMode.RANDOM, 10, random = Random(seed))
                .count { it.id.removePrefix("q").toInt() > 20 }
        }
        // Weight 3 vs 1 → expected clearly more than half unseen.
        assertTrue("unseen share was ${unseen / 2000.0}", unseen > 1300)
    }

    @Test fun `grading counts correct, incorrect and unanswered and negative marking`() {
        val session = PracticeEngine.buildSession(bank.take(4), Random(3))
        val answers = mapOf(
            session[0].mcq.id to session[0].mcq.correctOption,
            session[1].mcq.id to session[1].displayOrder.first { it != session[1].mcq.correctOption },
            session[2].mcq.id to "z", // invalid key is ignored
        )
        val score = PracticeEngine.grade(session, answers, marksPerQuestion = 1.0, negativeMark = 0.25)
        assertEquals(1, score.correct)
        assertEquals(1, score.incorrect)
        assertEquals(2, score.unanswered)
        assertEquals(0.75, score.obtained, 1e-9)
        assertEquals(50.0, score.accuracy, 1e-9)
        assertEquals(0.0, PracticeEngine.grade(session, emptyMap(), negativeMark = 1.0).obtained, 1e-9)
    }

    @Test fun `stats update only for answered questions`() {
        val session = PracticeEngine.buildSession(bank.take(2), Random(4))
        val score = PracticeEngine.grade(session, mapOf(session[0].mcq.id to session[0].mcq.correctOption))
        val updated = PracticeEngine.updatedStats(emptyMap(), score, now = 99)
        assertEquals(setOf(session[0].mcq.id), updated.keys)
        assertEquals(QuestionStat(1, 1, true, 99), updated[session[0].mcq.id])
    }
}
