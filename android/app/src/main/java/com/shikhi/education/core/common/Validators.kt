package com.shikhi.education.core.common

import com.shikhi.education.core.model.StudentGroup

enum class ValidationError {
    REQUIRED,
    INVALID_EMAIL,
    PASSWORD_TOO_SHORT,
    PASSWORD_WEAK,
    PASSWORD_MISMATCH,
    TOO_SHORT,
    TOO_LONG,
    INVALID_CLASS,
    GROUP_REQUIRED,
    GROUP_NOT_ALLOWED,
}

/** Input validation. Limits mirror the Firestore Security Rules for `users/{uid}`. */
object Validators {
    const val PASSWORD_MIN = 8
    const val FULL_NAME_MIN = 2
    const val FULL_NAME_MAX = 80
    const val DISPLAY_NAME_MIN = 2
    const val DISPLAY_NAME_MAX = 30
    const val INSTITUTION_MAX = 120

    private val emailRegex = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")

    fun email(value: String): ValidationError? {
        val v = value.trim()
        return when {
            v.isEmpty() -> ValidationError.REQUIRED
            v.length > 254 || !emailRegex.matches(v) -> ValidationError.INVALID_EMAIL
            else -> null
        }
    }

    fun password(value: String): ValidationError? = when {
        value.isEmpty() -> ValidationError.REQUIRED
        value.length < PASSWORD_MIN -> ValidationError.PASSWORD_TOO_SHORT
        value.none { it.isLetter() } || value.none { it.isDigit() } -> ValidationError.PASSWORD_WEAK
        else -> null
    }

    fun passwordForLogin(value: String): ValidationError? =
        if (value.isEmpty()) ValidationError.REQUIRED else null

    fun confirmPassword(password: String, confirm: String): ValidationError? = when {
        confirm.isEmpty() -> ValidationError.REQUIRED
        password != confirm -> ValidationError.PASSWORD_MISMATCH
        else -> null
    }

    fun fullName(value: String): ValidationError? = lengthCheck(value, FULL_NAME_MIN, FULL_NAME_MAX)

    fun displayName(value: String): ValidationError? = lengthCheck(value, DISPLAY_NAME_MIN, DISPLAY_NAME_MAX)

    fun institution(value: String): ValidationError? =
        if (value.trim().length > INSTITUTION_MAX) ValidationError.TOO_LONG else null

    fun classLevel(value: Int?): ValidationError? = when {
        value == null -> ValidationError.REQUIRED
        !Curriculum.isValidClass(value) -> ValidationError.INVALID_CLASS
        else -> null
    }

    fun group(classLevel: Int?, group: StudentGroup?): ValidationError? = when {
        classLevel == null -> null
        Curriculum.requiresGroup(classLevel) && group == null -> ValidationError.GROUP_REQUIRED
        !Curriculum.requiresGroup(classLevel) && group != null -> ValidationError.GROUP_NOT_ALLOWED
        else -> null
    }

    /** Suggests a short public display name from a full name (first word, length-limited). */
    fun suggestDisplayName(fullName: String): String {
        val first = fullName.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
        val candidate = if (first.length >= DISPLAY_NAME_MIN) first else fullName.trim()
        return candidate.take(DISPLAY_NAME_MAX)
    }

    private fun lengthCheck(value: String, min: Int, max: Int): ValidationError? {
        val v = value.trim()
        return when {
            v.isEmpty() -> ValidationError.REQUIRED
            v.length < min -> ValidationError.TOO_SHORT
            v.length > max -> ValidationError.TOO_LONG
            else -> null
        }
    }
}
