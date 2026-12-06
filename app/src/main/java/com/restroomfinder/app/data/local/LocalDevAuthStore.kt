package com.restroomfinder.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.restroomfinder.app.data.remote.AuthErrorMapper
import com.restroomfinder.app.domain.model.RankLevel
import com.restroomfinder.app.domain.model.User
import com.restroomfinder.app.domain.model.UserRole
import com.restroomfinder.app.util.AppResult
import com.restroomfinder.app.util.AuthValidator.AuthIdentifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Debug-only local DataStore auth fallback used ONLY when `BuildConfig.DEBUG && USE_FIREBASE_EMULATOR`
 * and the local Firebase Emulator Suite is unreachable (e.g., emulator not started yet or running on
 * a physical device where 10.0.2.2 is unavailable).
 *
 * Never used in release builds or against production Firebase.
 */
@Singleton
class LocalDevAuthStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {

    private object Keys {
        val DEV_ACCOUNTS_JSON = stringPreferencesKey("dev_local_accounts_json")
        val ACTIVE_DEV_UID = stringPreferencesKey("dev_local_active_uid")
    }

    val activeDevUser: Flow<User?> =
        dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .map { prefs ->
                val activeUid = prefs[Keys.ACTIVE_DEV_UID] ?: return@map null
                parseAccounts(prefs[Keys.DEV_ACCOUNTS_JSON]).firstOrNull { it.uid == activeUid }?.toUser()
            }

    suspend fun register(
        name: String,
        identifier: AuthIdentifier,
        password: String
    ): AppResult<User> {
        val prefs = dataStore.data.first()
        val accounts = parseAccounts(prefs[Keys.DEV_ACCOUNTS_JSON]).toMutableList()
        if (accounts.any { it.identifierKey.equals(identifier.normalized, ignoreCase = true) }) {
            return AppResult.Error(AuthErrorMapper.REGISTRATION_CONFLICT_MESSAGE)
        }

        val now = System.currentTimeMillis()
        val uid = "dev_${UUID.randomUUID().toString().take(8)}"
        val record = DevAccountRecord(
            uid = uid,
            identifierKey = identifier.normalized,
            name = name.trim(),
            email = if (identifier is AuthIdentifier.Email) identifier.normalized else "",
            phone = if (identifier is AuthIdentifier.BangladeshPhone) identifier.normalized else null,
            avatarUrl = null,
            passwordHash = hashPassword(uid, password),
            createdAt = now
        )
        accounts.add(record)

        dataStore.edit { editable ->
            editable[Keys.DEV_ACCOUNTS_JSON] = serializeAccounts(accounts)
            editable[Keys.ACTIVE_DEV_UID] = uid
        }
        return AppResult.Success(record.toUser())
    }

    suspend fun login(
        identifier: AuthIdentifier,
        password: String
    ): AppResult<User> {
        val prefs = dataStore.data.first()
        val accounts = parseAccounts(prefs[Keys.DEV_ACCOUNTS_JSON])
        val record = accounts.firstOrNull {
            it.identifierKey.equals(identifier.normalized, ignoreCase = true)
        } ?: return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)

        if (record.passwordHash != hashPassword(record.uid, password)) {
            return AppResult.Error(AuthErrorMapper.INVALID_CREDENTIALS_MESSAGE)
        }

        dataStore.edit { editable ->
            editable[Keys.ACTIVE_DEV_UID] = record.uid
        }
        return AppResult.Success(record.toUser())
    }

    suspend fun updateUserProfile(uid: String, name: String): AppResult<Unit> {
        val prefs = dataStore.data.first()
        val accounts = parseAccounts(prefs[Keys.DEV_ACCOUNTS_JSON]).toMutableList()
        val index = accounts.indexOfFirst { it.uid == uid }
        if (index == -1) return AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)

        accounts[index] = accounts[index].copy(name = name.trim())
        dataStore.edit { editable ->
            editable[Keys.DEV_ACCOUNTS_JSON] = serializeAccounts(accounts)
        }
        return AppResult.Success(Unit)
    }

    suspend fun updateAvatarUrl(uid: String, avatarUrl: String?): AppResult<Unit> {
        val prefs = dataStore.data.first()
        val accounts = parseAccounts(prefs[Keys.DEV_ACCOUNTS_JSON]).toMutableList()
        val index = accounts.indexOfFirst { it.uid == uid }
        if (index == -1) return AppResult.Error(AuthErrorMapper.GENERIC_ERROR_MESSAGE)

        accounts[index] = accounts[index].copy(avatarUrl = avatarUrl)
        dataStore.edit { editable ->
            editable[Keys.DEV_ACCOUNTS_JSON] = serializeAccounts(accounts)
        }
        return AppResult.Success(Unit)
    }

    fun observeDevUser(uid: String): Flow<User?> =
        dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .map { prefs ->
                parseAccounts(prefs[Keys.DEV_ACCOUNTS_JSON]).firstOrNull { it.uid == uid }?.toUser()
            }

    suspend fun clearActiveSession() {
        dataStore.edit { editable ->
            editable.remove(Keys.ACTIVE_DEV_UID)
        }
    }

    private data class DevAccountRecord(
        val uid: String,
        val identifierKey: String,
        val name: String,
        val email: String,
        val phone: String?,
        val avatarUrl: String?,
        val passwordHash: String,
        val createdAt: Long
    ) {
        fun toUser(): User = User(
            uid = uid,
            name = name,
            email = email,
            phone = phone,
            avatarUrl = avatarUrl,
            points = 0,
            rank = RankLevel.EXPLORER,
            role = UserRole.USER,
            emailVerified = true,
            createdAt = createdAt,
            updatedAt = createdAt
        )
    }

    private fun parseAccounts(raw: String?): List<DevAccountRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        DevAccountRecord(
                            uid = obj.getString("uid"),
                            identifierKey = obj.getString("identifierKey"),
                            name = obj.getString("name"),
                            email = obj.optString("email", ""),
                            phone = obj.optString("phone", "").ifBlank { null },
                            avatarUrl = obj.optString("avatarUrl", "").ifBlank { null },
                            passwordHash = obj.getString("passwordHash"),
                            createdAt = obj.optLong("createdAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeAccounts(accounts: List<DevAccountRecord>): String {
        val arr = JSONArray()
        accounts.forEach { acc ->
            arr.put(
                JSONObject().apply {
                    put("uid", acc.uid)
                    put("identifierKey", acc.identifierKey)
                    put("name", acc.name)
                    put("email", acc.email)
                    put("phone", acc.phone.orEmpty())
                    put("avatarUrl", acc.avatarUrl.orEmpty())
                    put("passwordHash", acc.passwordHash)
                    put("createdAt", acc.createdAt)
                }
            )
        }
        return arr.toString()
    }

    private fun hashPassword(salt: String, password: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$password".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
