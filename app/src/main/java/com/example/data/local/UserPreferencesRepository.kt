package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.util.AppLanguage
import com.example.util.SecurityUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ai_note_prefs")

data class UserPreferences(
    val language: AppLanguage = AppLanguage.MYANMAR,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val sortOrder: SortOrder = SortOrder.MODIFIED_DESC,
    val autoCalcDefault: Boolean = true,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val lastBackupMillis: Long = 0L,
    val lastSyncDevice: String = ""
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val AUTO_CALC_DEFAULT = booleanPreferencesKey("auto_calc_default")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val LAST_BACKUP_MILLIS = longPreferencesKey("last_backup_millis")
        val LAST_SYNC_DEVICE = stringPreferencesKey("last_sync_device")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            language = prefs[Keys.LANGUAGE]?.let { raw ->
                AppLanguage.entries.firstOrNull { it.name == raw }
            } ?: AppLanguage.MYANMAR,
            themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                ThemeMode.entries.firstOrNull { it.name == raw }
            } ?: ThemeMode.SYSTEM,
            sortOrder = prefs[Keys.SORT_ORDER]?.let { raw ->
                SortOrder.entries.firstOrNull { it.name == raw }
            } ?: SortOrder.MODIFIED_DESC,
            autoCalcDefault = prefs[Keys.AUTO_CALC_DEFAULT] ?: true,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            pinSalt = prefs[Keys.PIN_SALT] ?: "",
            lastBackupMillis = prefs[Keys.LAST_BACKUP_MILLIS] ?: 0L,
            lastSyncDevice = prefs[Keys.LAST_SYNC_DEVICE] ?: ""
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setSortOrder(sortOrder: SortOrder) {
        context.dataStore.edit { it[Keys.SORT_ORDER] = sortOrder.name }
    }

    suspend fun setAutoCalcDefault(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CALC_DEFAULT] = enabled }
    }

    suspend fun enableAppLockWithPin(pin: String, biometricEnabled: Boolean) {
        val salt = SecurityUtils.generateSalt()
        val hash = SecurityUtils.hashPin(pin, salt)
        context.dataStore.edit {
            it[Keys.PIN_SALT] = salt
            it[Keys.PIN_HASH] = hash
            it[Keys.APP_LOCK_ENABLED] = true
            it[Keys.BIOMETRIC_ENABLED] = biometricEnabled
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun disableAppLock() {
        context.dataStore.edit {
            it[Keys.APP_LOCK_ENABLED] = false
            it[Keys.BIOMETRIC_ENABLED] = false
            it[Keys.PIN_HASH] = ""
            it[Keys.PIN_SALT] = ""
        }
    }

    suspend fun updateLastBackup(millis: Long, deviceName: String) {
        context.dataStore.edit {
            it[Keys.LAST_BACKUP_MILLIS] = millis
            it[Keys.LAST_SYNC_DEVICE] = deviceName
        }
    }
}
