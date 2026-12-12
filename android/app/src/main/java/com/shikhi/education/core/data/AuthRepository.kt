package com.shikhi.education.core.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

enum class AuthError { INVALID_CREDENTIALS, EMAIL_IN_USE, WEAK_PASSWORD, NETWORK, TOO_MANY_REQUESTS, CANCELLED, UNKNOWN }

class AuthException(val error: AuthError, cause: Throwable? = null) : Exception(error.name, cause)

data class SessionUser(val uid: String, val email: String?, val displayName: String?, val photoUrl: String?)

interface AuthRepository {
    /** Emits the signed-in user, or null when signed out. */
    val sessionUser: Flow<SessionUser?>
    val currentUid: String?
    suspend fun signInWithEmail(email: String, password: String): Result<Unit>
    suspend fun registerWithEmail(email: String, password: String): Result<String>
    suspend fun signInWithGoogleIdToken(idToken: String): Result<Unit>
    suspend fun sendPasswordReset(email: String): Result<Unit>
    /** Firebase ID token for authenticating requests to the Shikhi Worker API. */
    suspend fun idToken(forceRefresh: Boolean = false): String?
    fun signOut()
}

@Singleton
class FirebaseAuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
) : AuthRepository {

    override val sessionUser: Flow<SessionUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.toSession()) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    override val currentUid: String? get() = auth.currentUser?.uid

    override suspend fun signInWithEmail(email: String, password: String): Result<Unit> = runAuth {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    override suspend fun registerWithEmail(email: String, password: String): Result<String> = runAuth {
        val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        result.user?.uid ?: throw AuthException(AuthError.UNKNOWN)
    }

    override suspend fun signInWithGoogleIdToken(idToken: String): Result<Unit> = runAuth {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> = runAuth {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    override suspend fun idToken(forceRefresh: Boolean): String? =
        auth.currentUser?.getIdToken(forceRefresh)?.await()?.token

    override fun signOut() = auth.signOut()

    private fun FirebaseUser.toSession() = SessionUser(uid, email, displayName, photoUrl?.toString())

    private suspend fun <T> runAuth(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: AuthException) {
        Result.failure(e)
    } catch (e: Exception) {
        Result.failure(AuthException(mapError(e), e))
    }

    private fun mapError(e: Exception): AuthError = when (e) {
        is FirebaseAuthWeakPasswordException -> AuthError.WEAK_PASSWORD
        is FirebaseAuthUserCollisionException -> AuthError.EMAIL_IN_USE
        is FirebaseAuthInvalidCredentialsException, is FirebaseAuthInvalidUserException -> AuthError.INVALID_CREDENTIALS
        is FirebaseNetworkException -> AuthError.NETWORK
        is FirebaseTooManyRequestsException -> AuthError.TOO_MANY_REQUESTS
        else -> AuthError.UNKNOWN
    }
}
