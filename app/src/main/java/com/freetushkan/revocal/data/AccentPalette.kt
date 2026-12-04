package com.freetushkan.revocal.data

enum class AccentPalette(val preferenceValue: String) {
    SYSTEM("system"), BLUE("blue"), PURPLE("purple"), GREEN("green"), ORANGE("orange"), PINK("pink");

    companion object {
        fun fromPreference(value: String?): AccentPalette =
            entries.firstOrNull { it.preferenceValue == value } ?: SYSTEM
    }
}
