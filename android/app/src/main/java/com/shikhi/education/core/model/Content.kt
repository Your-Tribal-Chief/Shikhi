package com.shikhi.education.core.model

import kotlinx.serialization.Serializable

/** Offline content bundle for one chapter (published practice content only). */
@Serializable
data class ChapterBundle(
    val chapterId: String,
    val subjectId: String,
    val version: String,
    val topics: List<Topic> = emptyList(),
    val mcq: List<Mcq> = emptyList(),
    val written: List<WrittenQuestion> = emptyList(),
)

@Serializable
data class Text(val bn: String, val en: String? = null) {
    fun resolve(language: AppLanguage): String = if (language == AppLanguage.EN && !en.isNullOrBlank()) en else bn
}

@Serializable
data class Topic(val id: String, val title: Text, val material: Text, val order: Int = 0, val draft: Boolean = false)

@Serializable
data class McqOption(val key: String, val text: Text)

@Serializable
data class Mcq(
    val id: String,
    val text: Text,
    val options: List<McqOption>,
    /** Key of the correct option ("a".."f"). Present for practice questions only. */
    val correctOption: String,
    val explanation: Text? = null,
    val difficulty: String = "medium",
    val topic: String? = null,
    val qKind: String = "general",
    /** "verified" (human review), "computed" (answer calculated by code) or "draft" (not reviewed). */
    val origin: String = "verified",
) {
    val isImportant: Boolean get() = qKind == "important" || qKind == "board"
}

@Serializable
data class WrittenPart(val label: String, val marks: Double, val text: Text, val answer: Text? = null)

@Serializable
data class WrittenQuestion(
    val id: String,
    val qType: String,
    val marks: Double,
    val question: Text,
    val stimulus: Text? = null,
    val parts: List<WrittenPart>? = null,
    val modelAnswer: Text? = null,
    val board: String? = null,
    val year: Int? = null,
    val draft: Boolean = false,
)
