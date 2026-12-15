package io.github.abooodbah.leanrows

/**
 * The interface languages of desktop LeanRows 0.7.0: English, Simplified
 * Chinese and Japanese. [tag] is the locale the app's resources are read in,
 * and the value of the `language_tag` string in that language's table.
 */
enum class Language(val tag: String) {
    ENGLISH("en"),
    CHINESE_SIMPLIFIED("zh-CN"),
    JAPANESE("ja"),
    ;

    companion object {
        /**
         * The language for a system language tag such as `ja-JP` or
         * `zh-Hans-CN`, by the desktop's rule (`system_language` in its
         * `localization.rs`): Japanese for Japanese, Simplified Chinese for
         * Simplified Chinese, and English for everything else, Traditional
         * Chinese (`zh-TW`, `zh-HK`, `zh-MO`, `zh-Hant`) included.
         */
        fun ofSystem(tag: String): Language {
            val lower = tag.split('.', '@').first().replace('_', '-').lowercase()
            fun isLanguage(language: String) = lower == language || lower.startsWith("$language-")
            if (isLanguage("ja")) return JAPANESE
            if (!isLanguage("zh")) return ENGLISH
            val rest = "-" + lower.substring(2) + "-"
            return when {
                rest.contains("-hant-") -> ENGLISH
                rest.contains("-hans-") -> CHINESE_SIMPLIFIED
                listOf("-tw-", "-hk-", "-mo-").any { rest.contains(it) } -> ENGLISH
                else -> CHINESE_SIMPLIFIED
            }
        }
    }
}

/**
 * The Language choice in the settings sheet, saved under [key] next to the
 * theme, with the desktop's saved names.
 */
enum class LanguageChoice(val key: String) {
    SYSTEM("system"),
    ENGLISH("en"),
    CHINESE_SIMPLIFIED("zh-CN"),
    JAPANESE("ja"),
    ;

    /** The language this choice shows on a phone whose first language is [systemTag]. */
    fun resolve(systemTag: String): Language = when (this) {
        SYSTEM -> Language.ofSystem(systemTag)
        ENGLISH -> Language.ENGLISH
        CHINESE_SIMPLIFIED -> Language.CHINESE_SIMPLIFIED
        JAPANESE -> Language.JAPANESE
    }

    companion object {
        /**
         * A saved name, ignoring ASCII case. Anything else follows the phone:
         * settings saved by 0.3.0, which have no language, a name from a later
         * version, or a near miss.
         */
        fun of(key: String?): LanguageChoice = entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SYSTEM
    }
}
