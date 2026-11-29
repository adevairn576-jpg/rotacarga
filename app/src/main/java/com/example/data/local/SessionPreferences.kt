package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rotacarga_session")

data class SessionState(
    val verifiedTwoFactorUid: String? = null,
    val preferredRole: String = "DRIVER",
    val darkMode: Boolean = true,
    val pushNotificationsEnabled: Boolean = true,
    val autonomousModeEnabled: Boolean = true
)

class SessionPreferences(private val context: Context) {

    private object Keys {
        val VERIFIED_2FA_UID = stringPreferencesKey("verified_two_factor_uid")
        val PREFERRED_ROLE = stringPreferencesKey("preferred_role")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val PUSH_ENABLED = booleanPreferencesKey("push_enabled")
        val AUTONOMOUS_MODE = booleanPreferencesKey("autonomous_mode")
    }

    val sessionFlow: Flow<SessionState> = context.dataStore.data.map { prefs ->
        SessionState(
            verifiedTwoFactorUid = prefs[Keys.VERIFIED_2FA_UID],
            preferredRole = prefs[Keys.PREFERRED_ROLE] ?: "DRIVER",
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            pushNotificationsEnabled = prefs[Keys.PUSH_ENABLED] ?: true,
            autonomousModeEnabled = prefs[Keys.AUTONOMOUS_MODE] ?: true
        )
    }

    suspend fun setTwoFactorVerifiedForUid(uid: String?) {
        context.dataStore.edit { prefs ->
            if (uid.isNullOrBlank()) {
                prefs.remove(Keys.VERIFIED_2FA_UID)
            } else {
                prefs[Keys.VERIFIED_2FA_UID] = uid
            }
        }
    }

    suspend fun setPreferredRole(roleName: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PREFERRED_ROLE] = roleName
        }
    }

    suspend fun clearTwoFactorSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.VERIFIED_2FA_UID)
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }

    suspend fun setPushNotifications(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PUSH_ENABLED] = enabled
        }
    }

    suspend fun setAutonomousMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTONOMOUS_MODE] = enabled
        }
    }
}
