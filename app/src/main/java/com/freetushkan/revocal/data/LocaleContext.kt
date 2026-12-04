package com.freetushkan.revocal.data

import android.content.Context
import android.content.res.Configuration

object LocaleContext {
    fun wrap(base: Context): Context {
        val preference = base.getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getString("language", AppLanguage.SYSTEM.preferenceValue)
        val language = AppLanguage.fromPreference(preference)
        if (language == AppLanguage.SYSTEM) return base

        val locale = language.locale()
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return base.createConfigurationContext(configuration)
    }
}
