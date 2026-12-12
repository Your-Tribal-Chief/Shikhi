package com.shikhi.education

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ShikhiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        applyDefaultLanguageOnce()
    }

    /** Bangla is the default UI language regardless of the device locale (first launch only). */
    private fun applyDefaultLanguageOnce() {
        val prefs = getSharedPreferences("app_init", MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_LOCALE_INIT, false)) {
            if (AppCompatDelegate.getApplicationLocales().isEmpty) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("bn"))
            }
            prefs.edit { putBoolean(KEY_LOCALE_INIT, true) }
        }
    }

    private companion object {
        const val KEY_LOCALE_INIT = "default_locale_applied"
    }
}
