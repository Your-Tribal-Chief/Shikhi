package com.shikhi.education.core.data

import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.model.Chapter
import com.shikhi.education.core.model.ChapterBundle
import com.shikhi.education.core.model.Mcq
import com.shikhi.education.core.model.McqOption
import com.shikhi.education.core.model.Text
import com.shikhi.education.core.model.Topic
import com.shikhi.education.core.model.WrittenPart
import com.shikhi.education.core.model.WrittenQuestion
import com.shikhi.education.core.model.LocalizedText
import com.shikhi.education.core.model.StudentGroup
import com.shikhi.education.core.model.Subject
import com.shikhi.education.core.model.UserProfile

/**
 * Converts between domain models and Firestore field maps.
 * Timestamps (createdAt/updatedAt) are added by the repository, not here, so this stays
 * free of Firebase types and is unit-testable.
 */
object FirestoreMappers {
    const val ORIGIN_COMPUTED = "computed"
    const val ORIGIN_DRAFT = "draft"


    /** Profile fields a student is allowed to write (see firestore.rules validProfile). */
    fun profileFields(p: UserProfile): Map<String, Any?> = buildMap {
        put("fullName", p.fullName.trim())
        put("displayName", p.displayName.trim())
        put("classLevel", p.classLevel)
        put("group", p.group?.id)
        put("leaderboardOptIn", p.leaderboardOptIn)
        put("language", p.language.tag)
        p.institution?.trim()?.takeIf { it.isNotEmpty() }?.let { put("institution", it) }
        p.photoUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { put("photoUrl", it) }
    }

    fun profileFromMap(uid: String, data: Map<String, Any?>): UserProfile? {
        val fullName = data["fullName"] as? String ?: return null
        val classLevel = (data["classLevel"] as? Number)?.toInt() ?: return null
        return UserProfile(
            uid = uid,
            fullName = fullName,
            displayName = data["displayName"] as? String ?: fullName,
            classLevel = classLevel,
            group = StudentGroup.fromId(data["group"] as? String),
            institution = data["institution"] as? String,
            photoUrl = data["photoUrl"] as? String,
            leaderboardOptIn = data["leaderboardOptIn"] as? Boolean ?: true,
            language = AppLanguage.fromTag(data["language"] as? String),
        )
    }

    fun localized(value: Any?): LocalizedText? = when (value) {
        is String -> LocalizedText(value)
        is Map<*, *> -> (value["bn"] as? String)?.let { LocalizedText(it, value["en"] as? String) }
        else -> null
    }

    fun subjectFromMap(id: String, data: Map<String, Any?>): Subject? {
        val name = localized(data["name"]) ?: return null
        val levels = (data["classLevels"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
        if (levels.isEmpty()) return null
        return Subject(
            id = id,
            name = name,
            code = data["code"] as? String,
            classLevels = levels,
            groups = (data["groups"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
            order = (data["order"] as? Number)?.toInt() ?: 0,
            icon = data["icon"] as? String,
        )
    }

    fun chapterFromMap(id: String, data: Map<String, Any?>): Chapter? {
        val subjectId = data["subjectId"] as? String ?: return null
        val title = localized(data["title"]) ?: return null
        val number = (data["number"] as? Number)?.toInt() ?: 0
        val counts = data["counts"] as? Map<*, *>
        return Chapter(
            id = id,
            subjectId = subjectId,
            number = number,
            title = title,
            order = (data["order"] as? Number)?.toInt() ?: number,
            bundleVersion = data["bundleVersion"] as? String,
            mcqCount = (counts?.get("mcq") as? Number)?.toInt() ?: 0,
            writtenCount = (counts?.get("written") as? Number)?.toInt() ?: 0,
        )
    }

    // ---------- chapter bundles ----------

    private fun text(value: Any?): Text? = localized(value)?.let { Text(it.bn, it.en) }

    fun bundleFromMap(data: Map<String, Any?>): ChapterBundle? {
        val chapterId = data["chapterId"] as? String ?: return null
        val subjectId = data["subjectId"] as? String ?: return null
        val version = data["version"] as? String ?: return null
        return ChapterBundle(
            chapterId = chapterId,
            subjectId = subjectId,
            version = version,
            topics = (data["topics"] as? List<*>).orEmpty().mapNotNull { topicFromMap(it as? Map<*, *>) }
                .sortedBy { it.order },
            mcq = (data["mcq"] as? List<*>).orEmpty().mapNotNull { mcqFromMap(it as? Map<*, *>) },
            written = (data["written"] as? List<*>).orEmpty().mapNotNull { writtenFromMap(it as? Map<*, *>) },
        )
    }

    private fun topicFromMap(m: Map<*, *>?): Topic? {
        m ?: return null
        return Topic(
            id = m["id"] as? String ?: return null,
            title = text(m["title"]) ?: return null,
            material = text(m["material"]) ?: return null,
            order = (m["order"] as? Number)?.toInt() ?: 0,
        )
    }

    fun mcqFromMap(m: Map<*, *>?): Mcq? {
        m ?: return null
        val options = (m["options"] as? List<*>).orEmpty().mapNotNull { o ->
            val om = o as? Map<*, *> ?: return@mapNotNull null
            val key = om["key"] as? String ?: return@mapNotNull null
            val bn = om["bn"] as? String ?: return@mapNotNull null
            McqOption(key, Text(bn, om["en"] as? String))
        }
        val correct = m["correctOption"] as? String ?: return null
        if (options.size < 2 || options.none { it.key == correct }) return null
        return Mcq(
            id = m["id"] as? String ?: return null,
            text = text(m["text"]) ?: return null,
            options = options,
            correctOption = correct,
            explanation = text(m["explanation"]),
            difficulty = m["difficulty"] as? String ?: "medium",
            topic = m["topic"] as? String,
            qKind = m["qKind"] as? String ?: "general",
        )
    }

    private fun writtenFromMap(m: Map<*, *>?): WrittenQuestion? {
        m ?: return null
        return WrittenQuestion(
            id = m["id"] as? String ?: return null,
            qType = m["qType"] as? String ?: "short",
            marks = (m["marks"] as? Number)?.toDouble() ?: 0.0,
            question = text(m["question"]) ?: return null,
            stimulus = text(m["stimulus"]),
            parts = (m["parts"] as? List<*>)?.mapNotNull { p ->
                val pm = p as? Map<*, *> ?: return@mapNotNull null
                WrittenPart(
                    label = pm["label"] as? String ?: return@mapNotNull null,
                    marks = (pm["marks"] as? Number)?.toDouble() ?: 0.0,
                    text = text(pm["text"]) ?: return@mapNotNull null,
                    answer = text(pm["answer"]),
                )
            },
            modelAnswer = text(m["modelAnswer"]),
            board = m["board"] as? String,
            year = (m["year"] as? Number)?.toInt(),
        )
    }
}
