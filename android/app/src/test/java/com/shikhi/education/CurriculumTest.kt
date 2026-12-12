package com.shikhi.education

import com.shikhi.education.core.common.Curriculum
import com.shikhi.education.core.model.LocalizedText
import com.shikhi.education.core.model.StudentGroup
import com.shikhi.education.core.model.Subject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CurriculumTest {
    private fun subject(id: String, levels: List<Int>, groups: List<String> = emptyList(), order: Int = 0) =
        Subject(id, LocalizedText(id), null, levels, groups, order)

    @Test fun `group requirement starts at class 9`() {
        assertFalse(Curriculum.requiresGroup(8))
        assertTrue(Curriculum.requiresGroup(9))
        assertTrue(Curriculum.requiresGroup(12))
        assertTrue(Curriculum.isValidGroupFor(5, null))
        assertFalse(Curriculum.isValidGroupFor(5, StudentGroup.SCIENCE))
        assertFalse(Curriculum.isValidGroupFor(10, null))
    }

    @Test fun `changing to a lower class drops the group`() {
        assertNull(Curriculum.normalizeGroup(7, StudentGroup.SCIENCE))
        assertEquals(StudentGroup.BUSINESS, Curriculum.normalizeGroup(11, StudentGroup.BUSINESS))
    }

    @Test fun `subjects are filtered by class and group and sorted`() {
        val all = listOf(
            subject("physics", listOf(9, 10), listOf("science"), order = 5),
            subject("bangla", listOf(9, 10), order = 1),
            subject("accounting", listOf(9, 10), listOf("business"), order = 6),
            subject("math6", listOf(6), order = 2),
            subject("english", listOf(9, 10), order = 1),
        )
        val science10 = Curriculum.visibleSubjects(all, 10, StudentGroup.SCIENCE).map { it.id }
        assertEquals(listOf("bangla", "english", "physics"), science10)

        val business9 = Curriculum.visibleSubjects(all, 9, StudentGroup.BUSINESS).map { it.id }
        assertEquals(listOf("bangla", "english", "accounting"), business9)

        // Group-specific subjects are hidden when the student has no group.
        assertEquals(listOf("bangla", "english"), Curriculum.visibleSubjects(all, 9, null).map { it.id })
        assertEquals(listOf("math6"), Curriculum.visibleSubjects(all, 6, null).map { it.id })
    }
}
