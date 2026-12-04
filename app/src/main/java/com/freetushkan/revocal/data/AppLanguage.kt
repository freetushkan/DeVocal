package com.freetushkan.revocal.data

import java.util.Locale

enum class AppLanguage(val preferenceValue: String) {
    SYSTEM("system"),
    ENGLISH("en"),
    RUSSIAN("ru");

    fun locale(): Locale = when (this) {
        SYSTEM -> Locale.getDefault()
        ENGLISH -> Locale.ENGLISH
        RUSSIAN -> Locale.forLanguageTag("ru")
    }

    companion object {
        fun fromPreference(value: String?): AppLanguage =
            entries.firstOrNull { it.preferenceValue == value } ?: SYSTEM
    }
}
