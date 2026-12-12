package com.shikhi.education.core.common

import com.shikhi.education.core.model.StudentGroup
import com.shikhi.education.core.model.Subject

/** Pure curriculum rules shared by registration, profile editing and content filtering. */
object Curriculum {
    const val MIN_CLASS = 1
    const val MAX_CLASS = 12
    /** Group division starts from class 9 (SSC and HSC levels). */
    const val FIRST_GROUP_CLASS = 9

    val classLevels: List<Int> = (MIN_CLASS..MAX_CLASS).toList()

    fun isValidClass(classLevel: Int): Boolean = classLevel in MIN_CLASS..MAX_CLASS

    fun requiresGroup(classLevel: Int): Boolean = classLevel >= FIRST_GROUP_CLASS

    fun isValidGroupFor(classLevel: Int, group: StudentGroup?): Boolean =
        if (requiresGroup(classLevel)) group != null else group == null

    /** Normalizes the group when the class changes (drops group below class 9). */
    fun normalizeGroup(classLevel: Int, group: StudentGroup?): StudentGroup? =
        if (requiresGroup(classLevel)) group else null

    fun isSubjectVisible(subject: Subject, classLevel: Int, group: StudentGroup?): Boolean {
        if (classLevel !in subject.classLevels) return false
        if (subject.groups.isEmpty()) return true
        return group != null && group.id in subject.groups
    }

    fun visibleSubjects(all: List<Subject>, classLevel: Int, group: StudentGroup?): List<Subject> =
        all.filter { isSubjectVisible(it, classLevel, group) }
            .sortedWith(compareBy<Subject>({ it.order }, { it.id }))
}
