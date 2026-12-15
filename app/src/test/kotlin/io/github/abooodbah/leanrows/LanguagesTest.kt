package io.github.abooodbah.leanrows

import org.junit.Assert.assertEquals
import org.junit.Test

/** The desktop's language rules, with the cases of its tests/localization.rs at v0.8.0. */
class LanguagesTest {
    @Test fun theSystemLanguagePicksTheInterface() {
        for (tag in listOf("ja", "ja-JP", "JA-jp", "ja_JP.UTF-8", "ja_JP", "ja-Jpan-JP", "ja@euro")) {
            assertEquals(tag, Language.JAPANESE, Language.ofSystem(tag))
        }
        // Simplified Chinese tags pick Simplified Chinese; Android gives zh-CN,
        // zh-SG, zh-Hans-CN and the like.
        for (tag in listOf("zh-CN", "zh-cn", "zh", "zh-SG", "zh-Hans", "zh-Hans-CN", "zh-Hans-HK", "zh-Hans-SG", "zh_CN.UTF-8", "zh_CN")) {
            assertEquals(tag, Language.CHINESE_SIMPLIFIED, Language.ofSystem(tag))
        }
        // Traditional Chinese, every other language and anything unreadable keep English.
        for (tag in listOf(
            "en-US", "en", "", "de-DE", "fr-FR", "jax", "jv-ID", "zh-TW", "zh-HK", "zh-MO", "zh-Hant",
            "zh-Hant-TW", "zh-Hant-HK", "zh_TW.UTF-8", "ZH-tw", "zhx", "z", "-", "und",
        )) {
            assertEquals("\"$tag\"", Language.ENGLISH, Language.ofSystem(tag))
        }
    }

    @Test fun aSavedChoiceOverridesThePhone() {
        assertEquals(Language.JAPANESE, LanguageChoice.SYSTEM.resolve("ja-JP"))
        assertEquals(Language.ENGLISH, LanguageChoice.SYSTEM.resolve("fr-FR"))
        assertEquals(Language.ENGLISH, LanguageChoice.ENGLISH.resolve("zh-CN"))
        assertEquals(Language.ENGLISH, LanguageChoice.ENGLISH.resolve("ja-JP"))
        assertEquals(Language.CHINESE_SIMPLIFIED, LanguageChoice.CHINESE_SIMPLIFIED.resolve("en-US"))
        assertEquals(Language.JAPANESE, LanguageChoice.JAPANESE.resolve("zh-CN"))
    }

    @Test fun choicesAreSavedUnderTheDesktopsNames() {
        assertEquals(listOf("system", "en", "zh-CN", "ja"), LanguageChoice.entries.map { it.key })
        assertEquals(listOf("en", "zh-CN", "ja"), Language.entries.map { it.tag })
        for (choice in LanguageChoice.entries) {
            assertEquals(choice, LanguageChoice.of(choice.key))
            assertEquals(choice, LanguageChoice.of(choice.key.uppercase()))
        }
        // Settings saved by 0.3.0 have no language; a name from a later
        // version or a near miss follows the phone too, as an unknown theme does.
        for (name in listOf(null, "", "fr", "zh", "zh-TW", "english", "ja ", " en", "jap")) {
            assertEquals("\"$name\"", LanguageChoice.SYSTEM, LanguageChoice.of(name))
        }
    }
}
