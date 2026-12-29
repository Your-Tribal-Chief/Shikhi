package com.shikhi.education.core.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.shikhi.education.core.di.ApplicationScope
import com.shikhi.education.core.exam.ExamRepository
import com.shikhi.education.core.notify.Notifications
import com.shikhi.education.core.tutor.TutorRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

enum class DeleteOutcome { DONE, NEEDS_RECENT_LOGIN, FAILED }

/**
 * Deletes the account and everything that identifies the student. Exam attempts and results stay
 * under a random ID without name or email, because the rules use them to stop double counting.
 */
@Singleton
class AccountRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val exams: ExamRepository,
    private val study: StudyRepository,
    private val curriculum: CurriculumRepository,
    private val tutor: TutorRepository,
    private val settings: SettingsRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /** Clears everything stored on this phone for the signed-in student. */
    suspend fun clearLocal() {
        curriculum.clearCache()
        study.clearAll()
        exams.clear()
        tutor.saveOwnKey(null)
        settings.setReminderEnabled(false)
        runCatching { Notifications.disable(context) }
    }

    suspend fun delete(): DeleteOutcome {
        val user = auth.currentUser ?: return DeleteOutcome.FAILED
        // Firebase only lets a recently signed-in user delete the account; check before touching data.
        // Both times come from Google's servers: user.metadata can lag behind a fresh sign-in, and
        // the phone's own clock may be wrong.
        val token = runCatching { withTimeoutOrNull(20_000) { user.getIdToken(true).await() } }.getOrNull() ?: return DeleteOutcome.FAILED
        if (token.issuedAtTimestamp - token.authTimestamp > 4 * 60) return DeleteOutcome.NEEDS_RECENT_LOGIN
        // Runs outside the screen's scope: the screen disappears as soon as the profile is gone.
        return scope.async {
            runCatching {
                exams.leaveLeaderboards()
                val profile = db.collection("users").document(user.uid)
                val practice = profile.collection("practice_results").get().await().documents
                practice.chunked(400).forEach { part ->
                    db.batch().also { b -> part.forEach { b.delete(it.reference) } }.commit().await()
                }
                profile.delete().await()
                user.delete().await()
                clearLocal()
                auth.signOut()
            }.fold({ DeleteOutcome.DONE }, { DeleteOutcome.FAILED })
        }.await()
    }
}
