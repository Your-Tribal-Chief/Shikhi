package com.shikhi.education.core.practice

import com.shikhi.education.core.model.Mcq
import kotlin.math.ln
import kotlin.random.Random

enum class PracticeMode { RANDOM, NEW, INCORRECT, ALL, IMPORTANT, REVISION }

/** Local per-question history used to steer selection (never deletes questions permanently). */
data class QuestionStat(
    val attempts: Int = 0,
    val correct: Int = 0,
    val lastCorrect: Boolean? = null,
    val lastAnsweredAt: Long = 0L,
)

/** A question as shown in one session: options in a fixed, shuffled order. */
data class SessionQuestion(
    val mcq: Mcq,
    /** Original option keys in display order. */
    val displayOrder: List<String>,
) {
    val correctDisplayIndex: Int get() = displayOrder.indexOf(mcq.correctOption)
    fun keyAt(displayIndex: Int): String = displayOrder[displayIndex]
}

data class QuestionOutcome(val question: SessionQuestion, val chosenKey: String?) {
    val answered: Boolean get() = chosenKey != null
    val correct: Boolean get() = chosenKey == question.mcq.correctOption
}

data class PracticeScore(
    val outcomes: List<QuestionOutcome>,
    val marksPerQuestion: Double,
    val negativeMark: Double,
) {
    val total: Int get() = outcomes.size
    val correct: Int get() = outcomes.count { it.correct }
    val incorrect: Int get() = outcomes.count { it.answered && !it.correct }
    val unanswered: Int get() = outcomes.count { !it.answered }
    val totalMarks: Double get() = total * marksPerQuestion
    val obtained: Double get() = (correct * marksPerQuestion - incorrect * negativeMark).coerceAtLeast(0.0)
    /** Accuracy over attempted questions (0–100). */
    val accuracy: Double get() = if (correct + incorrect == 0) 0.0 else correct * 100.0 / (correct + incorrect)
}

/**
 * Practice question selection and session generation. Randomization happens only when a new
 * session is created; the resulting [SessionQuestion] list is immutable for that attempt.
 */
object PracticeEngine {

    /** Weight per question for RANDOM mode: unseen > previously wrong > previously right. */
    fun weight(stat: QuestionStat?, recentlySeen: Boolean): Double {
        val base = when {
            stat == null || stat.attempts == 0 -> 3.0
            stat.lastCorrect == false -> 2.0
            else -> 1.0
        }
        return if (recentlySeen) base * 0.25 else base
    }

    fun eligible(questions: List<Mcq>, stats: Map<String, QuestionStat>, mode: PracticeMode): List<Mcq> = when (mode) {
        PracticeMode.NEW -> questions.filter { (stats[it.id]?.attempts ?: 0) == 0 }
        PracticeMode.INCORRECT -> questions.filter { stats[it.id]?.lastCorrect == false }
        PracticeMode.IMPORTANT -> questions.filter { it.isImportant }
        PracticeMode.REVISION -> questions.filter { (stats[it.id]?.attempts ?: 0) > 0 }
        PracticeMode.RANDOM, PracticeMode.ALL -> questions
    }

    /**
     * Picks up to [count] questions. RANDOM uses weighted sampling without replacement
     * (Efraimidis–Spirakis); REVISION prefers the least recently answered; others are uniform.
     */
    fun select(
        questions: List<Mcq>,
        stats: Map<String, QuestionStat>,
        mode: PracticeMode,
        count: Int,
        recentIds: Set<String> = emptySet(),
        random: Random = Random.Default,
    ): List<Mcq> {
        val pool = eligible(questions, stats, mode)
        val n = if (mode == PracticeMode.ALL) pool.size else count.coerceAtMost(pool.size)
        if (n <= 0) return emptyList()
        return when (mode) {
            PracticeMode.RANDOM -> pool
                .map { q ->
                    val w = weight(stats[q.id], q.id in recentIds)
                    val u = random.nextDouble().coerceIn(1e-12, 1.0)
                    q to ln(u) / w // log of u^(1/w); larger is better
                }
                .sortedByDescending { it.second }
                .take(n)
                .map { it.first }
            PracticeMode.REVISION -> pool
                .shuffled(random)
                .sortedBy { stats[it.id]?.lastAnsweredAt ?: 0L }
                .take(n)
            else -> pool.shuffled(random).take(n)
        }
    }

    /** Shuffles question order and option order, keeping the original keys for grading. */
    fun buildSession(selected: List<Mcq>, random: Random = Random.Default): List<SessionQuestion> =
        selected.shuffled(random).map { q -> SessionQuestion(q, q.options.map { it.key }.shuffled(random)) }

    fun grade(
        session: List<SessionQuestion>,
        answers: Map<String, String>,
        marksPerQuestion: Double = 1.0,
        negativeMark: Double = 0.0,
    ): PracticeScore {
        val outcomes = session.map { sq ->
            val chosen = answers[sq.mcq.id]?.takeIf { key -> sq.displayOrder.contains(key) }
            QuestionOutcome(sq, chosen)
        }
        return PracticeScore(outcomes, marksPerQuestion, negativeMark)
    }

    /** Updated stats after a session (only answered questions change). */
    fun updatedStats(previous: Map<String, QuestionStat>, score: PracticeScore, now: Long): Map<String, QuestionStat> =
        score.outcomes.filter { it.answered }.associate { o ->
            val old = previous[o.question.mcq.id] ?: QuestionStat()
            o.question.mcq.id to old.copy(
                attempts = old.attempts + 1,
                correct = old.correct + if (o.correct) 1 else 0,
                lastCorrect = o.correct,
                lastAnsweredAt = now,
            )
        }
}
