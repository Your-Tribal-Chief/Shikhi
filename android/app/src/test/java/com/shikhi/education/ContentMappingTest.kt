package com.shikhi.education

import com.shikhi.education.core.data.FirestoreMappers
import com.shikhi.education.core.designsystem.Markdown
import com.shikhi.education.core.designsystem.MdBlock
import com.shikhi.education.core.model.ChapterBundle
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentMappingTest {
    private val bundleMap: Map<String, Any?> = mapOf(
        "chapterId" to "ssc_physics_ch01",
        "subjectId" to "ssc_physics",
        "version" to "abc123",
        "topics" to listOf(mapOf("id" to "t1", "title" to mapOf("bn" to "শিরোনাম"), "material" to mapOf("bn" to "## হেড"), "order" to 1L)),
        "mcq" to listOf(
            mapOf(
                "id" to "q1", "text" to mapOf("bn" to "প্রশ্ন"), "correctOption" to "b", "difficulty" to "easy",
                "options" to listOf(mapOf("key" to "a", "bn" to "এক"), mapOf("key" to "b", "bn" to "দুই")),
                "explanation" to mapOf("bn" to "ব্যাখ্যা"), "qKind" to "board",
            ),
            // malformed: correct option not among options -> dropped
            mapOf("id" to "q2", "text" to mapOf("bn" to "x"), "correctOption" to "z",
                "options" to listOf(mapOf("key" to "a", "bn" to "এক"), mapOf("key" to "b", "bn" to "দুই"))),
        ),
        "written" to listOf(
            mapOf(
                "id" to "w1", "qType" to "creative", "marks" to 10L, "question" to mapOf("bn" to "প্র"),
                "stimulus" to mapOf("bn" to "উদ্দীপক"),
                "parts" to listOf(mapOf("label" to "ক", "marks" to 1L, "text" to mapOf("bn" to "ক"), "answer" to mapOf("bn" to "উ"))),
            ),
        ),
    )

    @Test fun `bundle maps from firestore and survives JSON cache round trip`() {
        val bundle = FirestoreMappers.bundleFromMap(bundleMap)!!
        assertEquals(1, bundle.mcq.size)
        assertTrue(bundle.mcq[0].isImportant)
        assertEquals(10.0, bundle.written[0].marks, 0.0)
        assertEquals("উ", bundle.written[0].parts!![0].answer!!.bn)
        val json = Json { ignoreUnknownKeys = true }
        val decoded = json.decodeFromString(ChapterBundle.serializer(), json.encodeToString(ChapterBundle.serializer(), bundle))
        assertEquals(bundle, decoded)
    }

    @Test fun `bundle without version is rejected`() {
        assertNull(FirestoreMappers.bundleFromMap(bundleMap - "version"))
    }

    @Test fun `markdown subset parsing`() {
        val blocks = Markdown.parse("## শিরোনাম\n- এক\n\nসাধারণ **গাঢ়** লেখা\n| রাশি | একক |\n|---|---|\n| ভর | kg |\n")
        assertEquals(MdBlock.Heading(2, "শিরোনাম"), blocks[0])
        assertEquals(MdBlock.Bullet("এক"), blocks[1])
        assertEquals(MdBlock.Paragraph("সাধারণ **গাঢ়** লেখা"), blocks[2])
        assertEquals(MdBlock.Table(listOf(listOf("রাশি", "একক"), listOf("ভর", "kg"))), blocks[3])
        assertEquals("সাধারণ গাঢ় লেখা", Markdown.inline("সাধারণ **গাঢ়** লেখা").text)
    }
}
