package com.shikhi.education.core.data

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

interface SettingsRepository {
    val themeMode: Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)
    fun currentLanguage(): AppLanguage
    fun setLanguage(language: AppLanguage)
    /** Show AI-written drafts that nobody has reviewed yet (off by default). */
    val showDrafts: Flow<Boolean>
    suspend fun setShowDrafts(show: Boolean)
    val reminderEnabled: Flow<Boolean>
    suspend fun setReminderEnabled(enabled: Boolean)
}

@Singleton
class DefaultSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    private val themeKey = stringPreferencesKey("theme_mode")

    override val themeMode: Flow<ThemeMode> = dataStore.data.map { prefs ->
        prefs[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[themeKey] = mode.name }
    }

    private val draftsKey = booleanPreferencesKey("show_drafts")
    private val reminderKey = booleanPreferencesKey("daily_reminder")

    override val showDrafts: Flow<Boolean> = dataStore.data.map { it[draftsKey] ?: false }.distinctUntilChanged()
    override suspend fun setShowDrafts(show: Boolean) { dataStore.edit { it[draftsKey] = show } }
    override val reminderEnabled: Flow<Boolean> = dataStore.data.map { it[reminderKey] ?: false }.distinctUntilChanged()
    override suspend fun setReminderEnabled(enabled: Boolean) { dataStore.edit { it[reminderKey] = enabled } }

    /** App language is stored by AppCompat (per-app locale), defaulting to Bangla. */
    override fun currentLanguage(): AppLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        return if (locales.isEmpty) AppLanguage.BN else AppLanguage.fromTag(locales[0]?.language)
    }

    override fun setLanguage(language: AppLanguage) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
    }
}
