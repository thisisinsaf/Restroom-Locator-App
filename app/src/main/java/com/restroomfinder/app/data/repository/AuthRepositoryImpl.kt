package com.restroomfinder.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.restroomfinder.app.BuildConfig
import com.restroomfinder.app.data.local.LocalDevAuthStore
import com.restroomfinder.app.data.remote.AuthErrorMapper
import com.restroomfinder.app.data.remote.FirestoreUserMapper
import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.SessionState
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole
import com.restroomfinder.app.domain.repository.AuthRepository
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.AuthValidator
import com.restroomfinder.app.util.AuthValidator.AuthIdentifier
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val dataStore: DataStore<Preferences>,
    private val localDevAuthStore: LocalDevAuthStore
) : AuthRepository {

    private object Keys {
        val GUEST_MODE = booleanPreferencesKey("guest_mode_active")
    }

    private val isLocalDevFallbackAllowed: Boolean
        get() = BuildConfig.DEBUG && BuildConfig.USE_FIREBASE_EMULATOR

    private val guestModeFlow: Flow<Boolean> =
        dataStore.data
            .catch { e ->
                if (e is IOException) emit(emptyPreferences()) else throw e
            }
            .map { prefs -> prefs[Keys.GUEST_MODE] ?: false }

    private val firebaseUserFlow: Flow<User?> = callbackFlow {
        var profileListener: ListenerRegistration? = null

        val authListener = FirebaseAuth.AuthStateListener { auth ->
            profileListener?.remove()
            profileListener = null

            val fbUser: FirebaseUser? = auth.currentUser
            if (fbUser == null) {
                trySend(null)
            } else {
                profileListener = firestore
                    .collection(FirestoreUserMapper.COLLECTION_USERS)
                    .document(fbUser.uid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null || snapshot == null || !snapshot.exists()) {
                            trySend(FirestoreUserMapper.fallbackFromFirebaseUser(fbUser))
                        } else {
                            trySend(FirestoreUserMapper.fromDocument(snapshot, fbUser))
                        }
                    }
            }
        }

        firebaseAuth.addAuthStateListener(authListener)
        awaitClose {
            profileListener?.remove()
            firebaseAuth.removeAuthStateListener(authListener)
        }
    }

    override val currentUser: Flow<User?> =
        combine(firebaseUserFlow, localDevAuthStore.activeDevUser) { fbUser, devUser ->
            fbUser ?: if (isLocalDevFallbackAllowed) devUser else null
        }

    override val sessionState: Flow<SessionState> =
        combine(currentUser, guestModeFlow) { user, isGuest ->
            when {
                user != null -> SessionState.Authenticated(user)
                isGuest -> SessionState.Guest
                else -> SessionState.Unauthenticated
            }
        }

    @Volatile
    private var lastDevUid: String? = null

    override val isAuthenticated: Boolean
        get() = firebaseAuth.currentUser != null || (isLocalDevFallbackAllowed && lastDevUid != null)

    override val currentUserId: String?
        get() = firebaseAuth.currentUser?.uid ?: if (isLocalDevFallbackAllowed) lastDevUid else null

    override suspend fun login(email: String, password: String): AppResult<User> {
        val identifier = AuthValidator.parseIdentifier(email)
            ?: return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)

        return try {
            val result = firebaseAuth
                .signInWithEmailAndPassword(identifier.authEmailForFirebase, password)
                .await()
            val fbUser = result.user
                ?: return AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)

            setGuestFlag(false)
            localDevAuthStore.clearActiveSession()
            lastDevUid = null

            val docRef = firestore
                .collection(FirestoreUserMapper.COLLECTION_USERS)
                .document(fbUser.uid)
            val snapshot = runCatching { docRef.get().await() }.getOrNull()

            val user = if (snapshot != null && snapshot.exists()) {
                FirestoreUserMapper.fromDocument(snapshot, fbUser)
            } else {
                val now = System.currentTimeMillis()
                val newUser = User(
                    uid = fbUser.uid,
                    name = fbUser.displayName?.takeIf { it.isNotBlank() }
                        ?: identifier.normalized.substringBefore('@'),
                    email = if (identifier is AuthIdentifier.Email) identifier.normalized else "",
                    phone = if (identifier is AuthIdentifier.BangladeshPhone) identifier.normalized else null,
                    points = 0,
                    rank = RankLevel.EXPLORER,
                    role = UserRole.USER,
                    emailVerified = fbUser.isEmailVerified,
                    createdAt = now,
                    updatedAt = now
                )
                runCatching { docRef.set(FirestoreUserMapper.toFirestoreMap(newUser)).await() }
                newUser
            }
            AppResult.Success(user)
        } catch (t: Throwable) {
            if (isLocalDevFallbackAllowed && AuthErrorMapper.isNetworkOrConnectionError(t)) {
                val localResult = localDevAuthStore.login(identifier, password)
                if (localResult is AppResult.Success) {
                    setGuestFlag(false)
                    lastDevUid = localResult.data.uid
                }
                localResult
            } else {
                AppResult.Error(AuthErrorMapper.mapLoginException(t))
            }
        }
    }

    override suspend fun loginWithGoogle(idToken: String): AppResult<User> {
        val trimmedToken = idToken.trim()
        if (trimmedToken.isEmpty()) {
            return AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)
        }

        return try {
            val credential = GoogleAuthProvider.getCredential(trimmedToken, null)
            val result = firebaseAuth.signInWithCredential(credential).await()
            val fbUser = result.user
                ?: return AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)

            setGuestFlag(false)
            localDevAuthStore.clearActiveSession()
            lastDevUid = null

            val docRef = firestore
                .collection(FirestoreUserMapper.COLLECTION_USERS)
                .document(fbUser.uid)
            val snapshot = runCatching { docRef.get().await() }.getOrNull()

            val user = if (snapshot != null && snapshot.exists()) {
                FirestoreUserMapper.fromDocument(snapshot, fbUser)
            } else {
                val now = System.currentTimeMillis()
                val displayName = fbUser.displayName?.trim()?.takeIf { it.length >= 2 }
                    ?: fbUser.email?.substringBefore('@')?.takeIf { it.length >= 2 }
                    ?: "Community User"
                val newUser = User(
                    uid = fbUser.uid,
                    name = displayName,
                    email = fbUser.email.orEmpty().trim().lowercase(),
                    phone = null,
                    avatarUrl = fbUser.photoUrl?.toString(),
                    points = 0,
                    rank = RankLevel.EXPLORER,
                    role = UserRole.USER,
                    locationsAdded = 0,
                    locationsApproved = 0,
                    ratingsCount = 0,
                    reportsCount = 0,
                    fcmToken = null,
                    emailVerified = fbUser.isEmailVerified,
                    createdAt = now,
                    updatedAt = now
                )
                runCatching { docRef.set(FirestoreUserMapper.toFirestoreMap(newUser)).await() }
                newUser
            }
            AppResult.Success(user)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapSocialLoginException(t))
        }
    }

    override suspend fun register(
        name: String,
        email: String,
        password: String
    ): AppResult<User> {
        val identifier = AuthValidator.parseIdentifier(email)
            ?: return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)

        return try {
            val trimmedName = name.trim()

            val result = firebaseAuth
                .createUserWithEmailAndPassword(identifier.authEmailForFirebase, password)
                .await()
            val fbUser = result.user
                ?: return AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)

            val profileUpdates = UserProfileChangeRequest.Builder()
                .setDisplayName(trimmedName)
                .build()
            runCatching { fbUser.updateProfile(profileUpdates).await() }

            val now = System.currentTimeMillis()
            val newUser = User(
                uid = fbUser.uid,
                name = trimmedName,
                email = if (identifier is AuthIdentifier.Email) identifier.normalized else "",
                phone = if (identifier is AuthIdentifier.BangladeshPhone) identifier.normalized else null,
                avatarUrl = null,
                points = 0,
                rank = RankLevel.EXPLORER,
                role = UserRole.USER,
                locationsAdded = 0,
                locationsApproved = 0,
                ratingsCount = 0,
                reportsCount = 0,
                fcmToken = null,
                emailVerified = fbUser.isEmailVerified,
                createdAt = now,
                updatedAt = now
            )

            firestore
                .collection(FirestoreUserMapper.COLLECTION_USERS)
                .document(fbUser.uid)
                .set(FirestoreUserMapper.toFirestoreMap(newUser))
                .await()

            setGuestFlag(false)
            localDevAuthStore.clearActiveSession()
            lastDevUid = null

            // Best-effort verification email for email-based registrations
            if (identifier is AuthIdentifier.Email) {
                runCatching { fbUser.sendEmailVerification().await() }
            }

            AppResult.Success(newUser)
        } catch (t: Throwable) {
            if (isLocalDevFallbackAllowed && AuthErrorMapper.isNetworkOrConnectionError(t)) {
                val localResult = localDevAuthStore.register(name, identifier, password)
                if (localResult is AppResult.Success) {
                    setGuestFlag(false)
                    lastDevUid = localResult.data.uid
                }
                localResult
            } else {
                AppResult.Error(AuthErrorMapper.mapRegisterException(t))
            }
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): AppResult<Unit> {
        return try {
            firebaseAuth.sendPasswordResetEmail(email.trim()).await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            when {
                AuthErrorMapper.shouldSwallowPasswordResetError(t) -> AppResult.Success(Unit)
                isLocalDevFallbackAllowed && AuthErrorMapper.isNetworkOrConnectionError(t) -> AppResult.Success(Unit)
                else -> AppResult.Error(AuthErrorMapper.mapPasswordResetException(t))
            }
        }
    }

    override suspend fun sendEmailVerification(): AppResult<Unit> {
        val fbUser = firebaseAuth.currentUser
            ?: return AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)
        return try {
            fbUser.sendEmailVerification().await()
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapLoginException(t))
        }
    }

    override suspend fun continueAsGuest() {
        setGuestFlag(true)
    }

    override suspend fun logout() {
        firebaseAuth.signOut()
        localDevAuthStore.clearActiveSession()
        lastDevUid = null
        setGuestFlag(false)
    }

    override suspend fun deleteAccount(): AppResult<Unit> {
        val fbUser = firebaseAuth.currentUser
        if (fbUser == null) {
            if (isLocalDevFallbackAllowed && lastDevUid != null) {
                localDevAuthStore.clearActiveSession()
                lastDevUid = null
                setGuestFlag(false)
                return AppResult.Success(Unit)
            }
            return AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)
        }
        return try {
            fbUser.delete().await()
            firebaseAuth.signOut()
            localDevAuthStore.clearActiveSession()
            lastDevUid = null
            setGuestFlag(false)
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(AuthErrorMapper.mapDeleteAccountException(t))
        }
    }

    private suspend fun setGuestFlag(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.GUEST_MODE] = enabled
        }
    }
}
