package com.shikhi.education

import com.shikhi.education.core.bank.BankQuestion
import com.shikhi.education.core.bank.BankSet
import com.shikhi.education.core.designsystem.MathFormat
import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.tutor.TutorProtocol
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BankAndTutorTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val assets = File("src/main/assets")

    @Test fun `every bundled question parses and renders without raw LaTeX`() {
        val index = json.decodeFromString<Map<String, List<BankSet>>>(File(assets, "bank/index.json").readText())
        var n = 0
        for ((subject, sets) in index) {
            val file = json.parseToJsonElement(File(assets, "bank/$subject.json").readText()).jsonObject
            val questions = file["sets"]!!.jsonArray.flatMap { it.jsonObject["questions"]!!.jsonArray }
                .map { json.decodeFromJsonElement(BankQuestion.serializer(), it) }
            assertEquals(sets.sumOf { it.count }, questions.size)
            questions.forEach { q ->
                n++
                assertTrue(q.id, q.options.any { it.key == q.correctOption })
                (listOf(q.text.bn, q.explanation!!.bn) + q.options.map { it.bn }).forEach {
                    assertFalse("${q.id}: $it", MathFormat.debugString(it).contains('\\'))
                }
            }
        }
        assertTrue(n > 3000)
    }

    @Test fun `request body carries the system prompt and history`() {
        val system = TutorProtocol.systemPrompt(3, null, AppLanguage.BN)
        assertTrue(system.contains("class 3") && system.contains("Bangla") && system.contains("short, simple"))
        val body = json.parseToJsonElement(TutorProtocol.body("openai/gpt-oss-120b", system, listOf("user" to "ভগ্নাংশ \"কী\"?"))).jsonObject
        val messages = body["messages"]!!.jsonArray
        assertEquals("system", messages[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("ভগ্নাংশ \"কী\"?", messages[1].jsonObject["content"]!!.jsonPrimitive.content)
        assertEquals("low", body["reasoning_effort"]!!.jsonPrimitive.content)
    }

    @Test fun `reply parsing drops hidden reasoning and survives bad input`() {
        assertEquals("উত্তর", TutorProtocol.reply("""{"choices":[{"message":{"content":"<think>x\ny</think>\nউত্তর"}}]}"""))
        assertNull(TutorProtocol.reply("""{"error":{"message":"no"}}"""))
        assertNull(TutorProtocol.reply("<html>"))
    }

    @Test fun `explain prompt states the verified answer`() {
        val p = TutorProtocol.explainPrompt("প্রশ্ন?", listOf("এক", "দুই"), "এক", "দুই", "কারণ")
        assertTrue(p.contains("আমার উত্তর: এক (ভুল)") && p.contains("সঠিক উত্তর: দুই") && p.contains("কেন ভুল"))
        assertFalse(TutorProtocol.explainPrompt("প্রশ্ন?", listOf("এক"), null, "এক", null).contains("আমার উত্তর কেন ভুল"))
    }
}
