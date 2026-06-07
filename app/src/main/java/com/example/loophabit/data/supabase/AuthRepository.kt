package com.example.loophabit.data.supabase

import android.content.Context
import com.example.loophabit.data.sync.AuthStateProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * Repository wrapper for Supabase Authentication operations.
 * Provides sign up, sign in, sign out, password reset, and auth state observation.
 *
 * Migrated to supabase-kt 3.x: uses DSL-style signInWith(Email) / signUpWith(Email)
 * and observes SessionStatus via the [auth.sessionStatus] StateFlow.
 */
class AuthRepository private constructor(
    private val context: Context
) : AuthStateProvider {

    private val _currentUser = MutableStateFlow<UserInfo?>(null)
    val currentUser = _currentUser.asStateFlow()

    private val _authState = MutableStateFlow<AuthState>(AuthState.Unknown)
    val authState = _authState.asStateFlow()

    init {
        if (!SupabaseClient.isInitialized()) {
            SupabaseClient.initialize(context)
        }
        listenToAuthChanges()
    }

    companion object {
        @Volatile private var INSTANCE: AuthRepository? = null

        fun getInstance(context: Context): AuthRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AuthRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    /** Sealed class representing authentication state. */
    sealed interface AuthState {
        data class Authenticated(val user: UserInfo) : AuthState
        data class Unauthenticated(val message: String?) : AuthState
        object Unknown : AuthState
        data class Error(val message: String) : AuthState
    }

    /** Listen to auth state changes and update flows. */
    private fun listenToAuthChanges() {
        CoroutineScope(Dispatchers.IO).launch {
            SupabaseClient.instance.auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        val user = status.session.user
                        if (user != null) {
                            _currentUser.value = user
                            _authState.value = AuthState.Authenticated(user)
                        } else {
                            _currentUser.value = null
                            _authState.value = AuthState.Error("Authenticated session did not include a user")
                        }
                    }
                    is SessionStatus.NotAuthenticated -> {
                        _currentUser.value = null
                        _authState.value = AuthState.Unauthenticated(null)
                    }
                    SessionStatus.Initializing -> {
                        // Initial load; no state change.
                    }
                    is SessionStatus.RefreshFailure -> {
                        _currentUser.value = null
                        _authState.value = AuthState.Unauthenticated(null)
                    }
                }
            }
        }
    }

    /**
     * Sign up with email, password, and metadata.
     * In 3.x the Email provider config only takes email+password, so custom
     * metadata is sent with the signup request. Passwords and resets are owned by
     * Supabase Auth; do not put password-reset secrets in user metadata.
     */
    suspend fun signUp(
        email: String,
        password: String,
        username: String,
        securityQuestion: String
    ): Result<UserInfo> {
        return try {
            val signedUpUser = SupabaseClient.instance.auth.signUpWith(Email) {
                this.email = email
                this.password = password
                data = JsonObject(
                    mapOf(
                        "username" to JsonPrimitive(username),
                        "security_question" to JsonPrimitive(securityQuestion)
                    )
                )
            }

            val currentSession = SupabaseClient.instance.auth.currentSessionOrNull()
            val sessionUser = currentSession?.user
            if (sessionUser != null) {
                _currentUser.value = sessionUser
                _authState.value = AuthState.Authenticated(sessionUser)
            } else {
                _authState.value = AuthState.Unauthenticated("Check your email to confirm your account before signing in.")
            }
            if (signedUpUser != null) {
                Result.success(signedUpUser)
            } else {
                Result.failure(Exception("Sign up succeeded but Supabase did not return a user"))
            }
        } catch (e: Exception) {
            _authState.value = AuthState.Error(e.message ?: "Sign up failed")
            Result.failure(e)
        }
    }

    /** Sign in with email and password. */
    suspend fun signIn(email: String, password: String): Result<UserInfo> {
        return try {
            SupabaseClient.instance.auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
            val user = SupabaseClient.instance.auth.currentSessionOrNull()?.user
            if (user != null) {
                _currentUser.value = user
                _authState.value = AuthState.Authenticated(user)
                Result.success(user)
            } else {
                Result.failure(Exception("Sign in succeeded but no user returned"))
            }
        } catch (e: Exception) {
            _authState.value = AuthState.Error(e.message ?: "Sign in failed")
            Result.failure(e)
        }
    }

    /** Sign out the current user. */
    suspend fun signOut(): Result<Unit> {
        return try {
            SupabaseClient.instance.auth.signOut()
            _currentUser.value = null
            _authState.value = AuthState.Unauthenticated("Signed out")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Send password reset email. */
    suspend fun resetPassword(email: String): Result<Unit> {
        return try {
            SupabaseClient.instance.auth.resetPasswordForEmail(email)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Update user password (requires active session). */
    suspend fun updatePassword(newPassword: String): Result<Unit> {
        return try {
            SupabaseClient.instance.auth.updateUser {
                this.password = newPassword
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Get current session (if any). */
    suspend fun getCurrentSession(): Result<Any?> {
        return try {
            val session = SupabaseClient.instance.auth.currentSessionOrNull()
            Result.success(session as Any?)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Get current user (from memory or session). */
    suspend fun getCurrentUser(): Result<UserInfo?> {
        return try {
            val session = SupabaseClient.instance.auth.currentSessionOrNull()
            val user = session?.user ?: _currentUser.value
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Check if user is currently signed in. */
    override val isSignedIn: Boolean
        get() = SupabaseClient.instance.auth.currentSessionOrNull() != null

    /** Get current user ID as UUID string (for use with profiles table). */
    override val remoteUserId: String?
        get() = SupabaseClient.instance.auth.currentSessionOrNull()?.user?.id

    override val email: String?
        get() = SupabaseClient.instance.auth.currentSessionOrNull()?.user?.email ?: _currentUser.value?.email

    val currentUsername: String?
        get() = currentMetadataValue("username")

    val currentSecurityQuestion: String?
        get() = currentMetadataValue("security_question")

    private fun currentMetadataValue(key: String): String? {
        val user = SupabaseClient.instance.auth.currentSessionOrNull()?.user ?: _currentUser.value
        return user?.userMetadata?.get(key)?.jsonPrimitive?.contentOrNull
    }
}
