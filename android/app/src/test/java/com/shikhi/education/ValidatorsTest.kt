package com.shikhi.education

import com.shikhi.education.core.common.ValidationError
import com.shikhi.education.core.common.Validators
import com.shikhi.education.core.model.StudentGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidatorsTest {
    @Test fun `email validation`() {
        assertEquals(ValidationError.REQUIRED, Validators.email("  "))
        assertEquals(ValidationError.INVALID_EMAIL, Validators.email("rahim@"))
        assertEquals(ValidationError.INVALID_EMAIL, Validators.email("rahim example.com"))
        assertEquals(ValidationError.INVALID_EMAIL, Validators.email("rahim@example.c"))
        assertNull(Validators.email(" rahim.uddin@example.com "))
    }

    @Test fun `password rules for registration`() {
        assertEquals(ValidationError.REQUIRED, Validators.password(""))
        assertEquals(ValidationError.PASSWORD_TOO_SHORT, Validators.password("abc12"))
        assertEquals(ValidationError.PASSWORD_WEAK, Validators.password("abcdefgh"))
        assertEquals(ValidationError.PASSWORD_WEAK, Validators.password("12345678"))
        assertNull(Validators.password("shikhi2026"))
    }

    @Test fun `login password only needs to be present`() {
        assertEquals(ValidationError.REQUIRED, Validators.passwordForLogin(""))
        assertNull(Validators.passwordForLogin("x"))
    }

    @Test fun `confirm password`() {
        assertEquals(ValidationError.PASSWORD_MISMATCH, Validators.confirmPassword("abc12345", "abc12346"))
        assertNull(Validators.confirmPassword("abc12345", "abc12345"))
    }

    @Test fun `name lengths mirror firestore rules`() {
        assertEquals(ValidationError.TOO_SHORT, Validators.fullName("A"))
        assertEquals(ValidationError.TOO_LONG, Validators.fullName("ক".repeat(81)))
        assertNull(Validators.fullName("রহিম উদ্দিন"))
        assertEquals(ValidationError.TOO_LONG, Validators.displayName("x".repeat(31)))
        assertNull(Validators.displayName("Rahim"))
        assertNull(Validators.institution(""))
        assertEquals(ValidationError.TOO_LONG, Validators.institution("x".repeat(121)))
    }

    @Test fun `class and group rules`() {
        assertEquals(ValidationError.REQUIRED, Validators.classLevel(null))
        assertEquals(ValidationError.INVALID_CLASS, Validators.classLevel(0))
        assertEquals(ValidationError.INVALID_CLASS, Validators.classLevel(13))
        assertNull(Validators.classLevel(12))
        assertEquals(ValidationError.GROUP_REQUIRED, Validators.group(9, null))
        assertEquals(ValidationError.GROUP_NOT_ALLOWED, Validators.group(8, StudentGroup.SCIENCE))
        assertNull(Validators.group(8, null))
        assertNull(Validators.group(11, StudentGroup.BUSINESS))
    }

    @Test fun `display name suggestion`() {
        assertEquals("রহিম", Validators.suggestDisplayName("  রহিম উদ্দিন "))
        assertEquals("Al", Validators.suggestDisplayName("Al Amin"))
        assertEquals("A B", Validators.suggestDisplayName("A B")) // first word too short -> full name
        assertEquals(30, Validators.suggestDisplayName("x".repeat(50)).length)
    }
}
