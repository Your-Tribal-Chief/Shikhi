package com.shikhi.education

import com.shikhi.education.core.data.FirestoreMappers
import com.shikhi.education.core.database.decodeList
import com.shikhi.education.core.database.encodeList
import com.shikhi.education.core.database.toEntity
import com.shikhi.education.core.database.toModel
import com.shikhi.education.core.designsystem.toBanglaDigits
import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.model.LocalizedText
import com.shikhi.education.core.model.StudentGroup
import com.shikhi.education.core.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MappersTest {
    private val profile = UserProfile(
        uid = "u1",
        fullName = "  রহিম উদ্দিন ",
        displayName = "Rahim",
        classLevel = 10,
        group = StudentGroup.SCIENCE,
        institution = "  ",
        photoUrl = null,
    )

    @Test fun `profile map contains only rule-permitted keys`() {
        val map = FirestoreMappers.profileFields(profile)
        val allowed = setOf(
            "fullName", "displayName", "classLevel", "group", "institution",
            "photoUrl", "leaderboardOptIn", "language", "notificationPrefs",
        )
        assertTrue(allowed.containsAll(map.keys))
        assertEquals("রহিম উদ্দিন", map["fullName"])
        assertEquals("science", map["group"])
        assertEquals(10, map["classLevel"])
        assertFalse("blank institution must be omitted", "institution" in map)
        assertFalse("role" in map)
    }

    @Test fun `profile without group writes explicit null`() {
        val map = FirestoreMappers.profileFields(profile.copy(classLevel = 5, group = null))
        assertTrue("group" in map)
        assertNull(map["group"])
    }

    @Test fun `profile round trip from firestore types`() {
        val data = mapOf<String, Any?>(
            "fullName" to "Karim", "displayName" to "K", "classLevel" to 11L,
            "group" to "business", "leaderboardOptIn" to false, "language" to "en",
        )
        val p = FirestoreMappers.profileFromMap("u2", data)!!
        assertEquals(11, p.classLevel)
        assertEquals(StudentGroup.BUSINESS, p.group)
        assertFalse(p.leaderboardOptIn)
        assertEquals(AppLanguage.EN, p.language)
        assertNull(FirestoreMappers.profileFromMap("u3", mapOf("displayName" to "x")))
    }

    @Test fun `subject parsing and cache round trip`() {
        val s = FirestoreMappers.subjectFromMap(
            "c10_physics",
            mapOf("name" to mapOf("bn" to "পদার্থবিজ্ঞান", "en" to "Physics"), "classLevels" to listOf(9L, 10L),
                "groups" to listOf("science"), "order" to 5L),
        )!!
        assertEquals(listOf(9, 10), s.classLevels)
        assertEquals("Physics", s.name.resolve(AppLanguage.EN))
        assertEquals("পদার্থবিজ্ঞান", s.name.resolve(AppLanguage.BN))
        assertEquals(s, s.toEntity(0L).toModel())
        assertNull(FirestoreMappers.subjectFromMap("x", mapOf("name" to "x", "classLevels" to emptyList<Long>())))
    }

    @Test fun `english falls back to bangla when missing`() {
        assertEquals("গণিত", LocalizedText("গণিত", null).resolve(AppLanguage.EN))
    }

    @Test fun `list encoding supports LIKE matching`() {
        assertEquals(",9,10,", encodeList(listOf(9, 10)))
        assertEquals(",", encodeList(emptyList()))
        assertEquals(listOf("9", "10"), decodeList(",9,10,"))
        assertTrue(",1,".contains(",1,") && !",10,11,".contains(",1,"))
    }

    @Test fun `bangla digits`() {
        assertEquals("১০", 10.toBanglaDigits())
        assertEquals("১২৩", 123.toBanglaDigits())
    }
}

class PracticeSyncTest {
    @Test fun `practice upload contains only rule-permitted fields and is unverified`() {
        val r = com.shikhi.education.core.database.PracticeResultEntity(
            id = "123e4567-e89b-12d3-a456-426614174000", subjectId = "ssc_physics", chapterId = "ssc_physics_ch01",
            mode = "RANDOM", total = 10, correct = 6, incorrect = 3, unanswered = 1, durationSec = 300, completedAt = 1_700_000_000_000,
        )
        val map = com.shikhi.education.core.data.PracticeSync.toFirestore(r)
        val allowed = setOf(
            "subjectId", "chapterId", "total", "correct", "incorrect", "unanswered", "durationSec",
            "completedAt", "syncedAt", "verified", "source", "clientAttemptId",
        )
        assertTrue(allowed.containsAll(map.keys))
        assertEquals(false, map["verified"])
        assertEquals("offline_practice", map["source"])
        assertFalse("mode" in map)
        assertEquals(10, (map["correct"] as Int) + (map["incorrect"] as Int) + (map["unanswered"] as Int))
    }
}
