package com.shikhi.education.core.data

import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.model.Chapter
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
        return Chapter(
            id = id,
            subjectId = subjectId,
            number = number,
            title = title,
            order = (data["order"] as? Number)?.toInt() ?: number,
        )
    }
}
