package com.shikhi.education.core.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.shikhi.education.core.model.UserProfile
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ProfileState {
    data object Loading : ProfileState
    data object Missing : ProfileState
    data class Present(val profile: UserProfile) : ProfileState
    data class Error(val cause: Throwable) : ProfileState
}

interface ProfileRepository {
    fun observeProfile(uid: String): Flow<ProfileState>
    suspend fun createProfile(profile: UserProfile): Result<Unit>
    suspend fun updateProfile(profile: UserProfile): Result<Unit>
}

@Singleton
class FirestoreProfileRepository @Inject constructor(
    private val db: FirebaseFirestore,
) : ProfileRepository {

    private fun doc(uid: String) = db.collection("users").document(uid)

    override fun observeProfile(uid: String): Flow<ProfileState> = callbackFlow {
        trySend(ProfileState.Loading)
        val registration = doc(uid).addSnapshotListener { snapshot, error ->
            when {
                error != null -> trySend(ProfileState.Error(error))
                snapshot == null || !snapshot.exists() -> {
                    // A cache-only "missing" may be stale; wait for the server unless offline data is all we have.
                    if (snapshot?.metadata?.isFromCache != true) trySend(ProfileState.Missing)
                }
                else -> {
                    val profile = FirestoreMappers.profileFromMap(uid, snapshot.data.orEmpty())
                    trySend(if (profile != null) ProfileState.Present(profile) else ProfileState.Missing)
                }
            }
        }
        awaitClose { registration.remove() }
    }

    override suspend fun createProfile(profile: UserProfile): Result<Unit> = runCatching {
        val data = FirestoreMappers.profileFields(profile) + mapOf(
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        doc(profile.uid).set(data).await()
        Unit
    }

    override suspend fun updateProfile(profile: UserProfile): Result<Unit> = runCatching {
        val fields = FirestoreMappers.profileFields(profile).toMutableMap<String, Any?>()
        // Optional fields that were cleared must be removed (rules allow absence, not empty strings).
        if ("institution" !in fields) fields["institution"] = FieldValue.delete()
        if ("photoUrl" !in fields) fields["photoUrl"] = FieldValue.delete()
        fields["updatedAt"] = FieldValue.serverTimestamp()
        doc(profile.uid).update(fields).await()
        Unit
    }
}
