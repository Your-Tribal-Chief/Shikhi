package com.shikhi.education.core.model

/** Academic group for classes 9–12. */
enum class StudentGroup(val id: String) {
    SCIENCE("science"),
    HUMANITIES("humanities"),
    BUSINESS("business");

    companion object {
        fun fromId(id: String?): StudentGroup? = entries.firstOrNull { it.id == id }
    }
}

enum class AppLanguage(val tag: String) {
    BN("bn"),
    EN("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: BN
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Bangla text with optional English translation. */
data class LocalizedText(val bn: String, val en: String? = null) {
    fun resolve(language: AppLanguage): String =
        if (language == AppLanguage.EN && !en.isNullOrBlank()) en else bn
}

data class UserProfile(
    val uid: String,
    val fullName: String,
    val displayName: String,
    val classLevel: Int,
    val group: StudentGroup?,
    val institution: String? = null,
    val photoUrl: String? = null,
    val leaderboardOptIn: Boolean = true,
    val language: AppLanguage = AppLanguage.BN,
)

data class Subject(
    val id: String,
    val name: LocalizedText,
    val code: String? = null,
    val classLevels: List<Int>,
    /** Empty = available to every group of the class. */
    val groups: List<String> = emptyList(),
    val order: Int = 0,
    val icon: String? = null,
)

data class Chapter(
    val id: String,
    val subjectId: String,
    val number: Int,
    val title: LocalizedText,
    val order: Int = 0,
    val bundleVersion: String? = null,
    val mcqCount: Int = 0,
    val writtenCount: Int = 0,
)
