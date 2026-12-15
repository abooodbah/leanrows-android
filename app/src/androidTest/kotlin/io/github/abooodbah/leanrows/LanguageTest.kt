package io.github.abooodbah.leanrows

import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The Simplified Chinese and Japanese interface of desktop LeanRows 0.7.0
 * and the Language choice in the settings sheet. The emulator's own language
 * is English. Each test starts from the defaults.
 */
@RunWith(AndroidJUnit4::class)
class LanguageTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val preferences get() = context.getSharedPreferences(SavedSettings.FILE, 0)

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).close()
    }

    @Before @After fun defaults() {
        preferences.edit().clear().commit()
        shell("wm size reset")
    }

    /** The app's resources as Android picks them for a phone with these languages, first first. */
    private fun resourcesFor(tags: String): Resources {
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocales(LocaleList.forLanguageTags(tags))
        return context.createConfigurationContext(configuration).resources
    }

    private val english by lazy { resourcesFor("en") }

    /**
     * Which table Android reads for each phone language. `zh-SG`, `zh-Hans`
     * and other Simplified Chinese tags fall back to `values-zh-rCN`;
     * Traditional Chinese keeps English, as on the desktop.
     */
    @Test
    fun simplifiedChineseTagsFallBackToTheChineseTable() {
        val expected = mapOf(
            "zh-CN" to "zh-CN", "zh-SG" to "zh-CN", "zh-Hans" to "zh-CN", "zh-Hans-CN" to "zh-CN",
            "zh-Hans-SG" to "zh-CN", "zh" to "zh-CN",
            "ja-JP" to "ja", "ja" to "ja",
            "zh-TW" to "en", "zh-HK" to "en", "zh-MO" to "en", "zh-Hant" to "en", "zh-Hant-TW" to "en",
            "en-US" to "en", "fr-FR" to "en", "en-US,ja-JP" to "en", "en-GB,zh-CN" to "en",
        )
        val found = expected.keys.associateWith { resourcesFor(it).getString(R.string.language_tag) }
        assertEquals(expected, found)
        assertEquals("查找", resourcesFor("zh-SG").getString(R.string.find))
        assertEquals("検索", resourcesFor("ja-JP").getString(R.string.find))
        assertEquals("Find", resourcesFor("zh-TW").getString(R.string.find))
    }

    private fun Viewer.openSettings() {
        onActivity { it.findViewById<View>(R.id.settings).performClick() }
        waitFor("the settings sheet") { it.settingsForTest?.isShowing == true }
    }

    private fun Viewer.sheetText(id: Int): String = onActivity { it.settingsForTest!!.findViewById<TextView>(id).text.toString() }

    private fun Viewer.choose(id: Int, choice: LanguageChoice) {
        onActivity { it.settingsForTest!!.findViewById<RadioButton>(id).performClick() }
        waitFor(choice.key) { it.languageForTest == choice }
    }

    private fun Viewer.buttonText(id: Int): String = onActivity { it.findViewById<TextView>(id).text.toString() }

    @Test
    fun theSettingsSheetChangesTheLanguageAtOnceAndKeepsThePlace() = Viewer.view("file/desktop/weather-stations.csv").use { viewer ->
        viewer.waitForScan()
        // A sorted view, scrolled down: the status line and the titles have words in them.
        viewer.onActivity { it.findViewById<HeaderView>(R.id.header).listener!!.tapped(1) }
        viewer.waitFor("the sort") { it.sortedForTest != null }
        viewer.onActivity { it.listForTest.scrollToPosition(150) }
        viewer.rowText(150)
        val first = viewer.firstVisible()
        val activity = viewer.onActivity { it }

        viewer.openSettings()
        val languages = listOf(R.id.language_system, R.id.language_english, R.id.language_chinese, R.id.language_japanese)
        assertEquals(listOf("System", "English", "简体中文", "日本語"), languages.map { viewer.sheetText(it) })
        assertTrue(viewer.onActivity { it.settingsForTest!!.findViewById<RadioButton>(R.id.language_system).isChecked })

        viewer.choose(R.id.language_japanese, LanguageChoice.JAPANESE)
        assertEquals("ja", preferences.getString("language", null))
        assertEquals("検索", viewer.buttonText(R.id.find))
        assertEquals("開く", viewer.buttonText(R.id.open))
        assertEquals("設定", viewer.onActivity { it.findViewById<View>(R.id.settings).contentDescription })
        assertEquals("設定", viewer.sheetText(R.id.settings_title))
        assertEquals("言語", viewer.sheetText(R.id.language_label))
        assertEquals(listOf("システム", "English", "简体中文", "日本語"), languages.map { viewer.sheetText(it) })
        assertEquals(
            listOf("システム", "ライト", "ダーク", "薄暗い", "夕暮れ"),
            listOf(R.id.theme_system, R.id.theme_light, R.id.theme_dark, R.id.theme_dim, R.id.theme_dusk).map { viewer.sheetText(it) },
        )
        assertEquals("行", viewer.onActivity { it.stateForTest!!.columns.names.row })
        assertEquals(listOf("列 1", "列 2"), viewer.onActivity { it.stateForTest!!.columns.titles.take(2) })
        assertTrue(viewer.onActivity { it.statusForTest }, viewer.onActivity { it.statusForTest }.contains("列 2"))
        assertTrue(viewer.onActivity { it.statusForTest }, viewer.onActivity { it.statusForTest }.contains("テキスト"))

        viewer.choose(R.id.language_chinese, LanguageChoice.CHINESE_SIMPLIFIED)
        assertEquals("zh-CN", preferences.getString("language", null))
        assertEquals("查找", viewer.buttonText(R.id.find))
        assertEquals("跟随系统", viewer.sheetText(R.id.language_system))
        assertEquals(listOf("第 1 列", "第 2 列"), viewer.onActivity { it.stateForTest!!.columns.titles.take(2) })

        viewer.choose(R.id.language_english, LanguageChoice.ENGLISH)
        assertEquals("Find", viewer.buttonText(R.id.find))
        assertEquals(listOf("Column 1", "Column 2"), viewer.onActivity { it.stateForTest!!.columns.titles.take(2) })

        // System follows the emulator, which is in English.
        viewer.choose(R.id.language_system, LanguageChoice.SYSTEM)
        assertEquals("system", preferences.getString("language", null))
        assertEquals("Find", viewer.buttonText(R.id.find))
        assertEquals("System", viewer.sheetText(R.id.language_system))

        // The same screen, the same file, still sorted, at the same place.
        assertTrue(viewer.onActivity { it } === activity)
        assertTrue(viewer.onActivity { it.sortedForTest } != null)
        assertTrue("first row ${viewer.firstVisible()}, was $first", abs(viewer.firstVisible() - first) <= 2)
    }

    @Test
    fun theChosenLanguageIsKeptForTheNextStart() {
        preferences.edit().putString("language", "ja").putString("theme", "dusk").commit()
        Viewer.view("file/desktop/weather-stations.csv").use { viewer ->
            viewer.waitForScan()
            assertEquals(LanguageChoice.JAPANESE, viewer.onActivity { it.languageForTest })
            assertEquals(Theme.DUSK, viewer.onActivity { it.themeForTest })
            assertEquals("検索", viewer.buttonText(R.id.find))
            assertEquals("列 1", viewer.onActivity { it.stateForTest!!.columns.titles[0] })
            viewer.openSettings()
            assertTrue(viewer.onActivity { it.settingsForTest!!.findViewById<RadioButton>(R.id.language_japanese).isChecked })
        }
    }

    /** Settings saved by 0.3.0 have a theme and a zoom and no language: the app follows the phone. */
    @Test
    fun settingsFromBeforeTheLanguageChoiceFollowThePhone() {
        for (saved in listOf(null, "zh-TW", "fr")) {
            preferences.edit().clear().putString("theme", "dim").putFloat("zoom", 1.1f).apply {
                if (saved != null) putString("language", saved)
            }.commit()
            Viewer.view("file/desktop/weather-stations.csv").use { viewer ->
                viewer.waitForScan()
                assertEquals("$saved", LanguageChoice.SYSTEM, viewer.onActivity { it.languageForTest })
                assertEquals(Theme.DIM, viewer.onActivity { it.themeForTest })
                assertEquals(1.1, viewer.onActivity { it.zoomForTest }, 0.001)
                assertEquals("Find", viewer.buttonText(R.id.find))
                assertEquals("Column 1", viewer.onActivity { it.stateForTest!!.columns.titles[0] })
                // An English phone: the activity keeps the resources Android picked.
                assertTrue(viewer.onActivity { it.wordsForTest === it.resources })
            }
        }
    }

    /** Every text, hint, description and tooltip under [root]. */
    private fun words(root: View): List<Pair<String, String>> {
        val found = mutableListOf<Pair<String, String>>()
        fun visit(view: View) {
            if (view.visibility != View.VISIBLE) return
            val name = if (view.id != View.NO_ID) view.resources.getResourceEntryName(view.id) else view.javaClass.simpleName
            if (view is TextView) {
                found += name to view.text.toString()
                view.hint?.let { found += name to it.toString() }
            }
            view.contentDescription?.let { found += name to it.toString() }
            view.tooltipText?.let { found += name to it.toString() }
            if (view is ViewGroup) for (index in 0 until view.childCount) visit(view.getChildAt(index))
        }
        visit(root)
        return found
    }

    /**
     * With Chinese or Japanese chosen on an English phone, no text that has a
     * translation shows in English: the layouts were inflated in English and
     * every one of their words has to be put on again.
     */
    @Test
    fun nothingThatHasATranslationStaysInEnglish() {
        for ((choice, tag) in listOf(LanguageChoice.JAPANESE to "ja", LanguageChoice.CHINESE_SIMPLIFIED to "zh-CN")) {
            val translated = resourcesFor(tag)
            val englishOnly = R.string::class.java.fields.map { it.getInt(null) }
                .map { english.getString(it) to translated.getString(it) }
                .filter { (en, other) -> en != other && !en.contains('%') }
                .map { it.first }
                .toSet()
            preferences.edit().putString("language", choice.key).commit()
            for (path in listOf("file/desktop/inline-windows-1252.csv", "file/xlsx/features.xlsx")) {
                Viewer.view(path).use { viewer ->
                    viewer.waitForScan()
                    viewer.onActivity { it.findViewById<View>(R.id.find).performClick() }
                    viewer.waitFor("the find bar") { it.findViewById<View>(R.id.find_bar).visibility == View.VISIBLE }
                    viewer.openSettings()
                    val shown = viewer.onActivity { words(it.window.decorView) + words(it.settingsForTest!!.window!!.decorView) }
                    val left = shown.filter { (_, text) -> text in englishOnly }
                    assertEquals("$tag, $path: English left on screen", emptyList<Pair<String, String>>(), left)
                }
            }
            Viewer.launch(Intent(Intent.ACTION_MAIN)).use { viewer ->
                viewer.waitFor("the empty screen") { it.messageForTest != null }
                val left = viewer.onActivity { words(it.window.decorView) }.filter { (_, text) -> text in englishOnly }
                assertEquals("$tag, empty screen: English left on screen", emptyList<Pair<String, String>>(), left)
            }
        }
    }

    /**
     * Every visible text under [root] that its view cuts: an ellipsis, a line
     * wider or more lines taller than the view, or a view that its parents or
     * the screen cut at the side. Views inside a scroll view are checked
     * across only, since scrolling shows the rest.
     */
    private fun cutText(root: View): List<String> {
        val problems = mutableListOf<String>()
        fun name(view: View) = if (view.id != View.NO_ID) view.resources.getResourceEntryName(view.id) else view.javaClass.simpleName
        fun location(view: View) = IntArray(2).also { view.getLocationInWindow(it) }
        fun visit(view: View, scrolls: Boolean) {
            if (view.visibility != View.VISIBLE) return
            if (view is TextView) {
                val shown = view.text.ifEmpty { view.hint ?: "" }.toString()
                if (shown.isNotEmpty()) {
                    val what = "${name(view)} \"$shown\""
                    val innerWidth = view.width - view.compoundPaddingLeft - view.compoundPaddingRight
                    val innerHeight = view.height - view.compoundPaddingTop - view.compoundPaddingBottom
                    val layout = view.layout
                    if (view.text.isEmpty()) {
                        val width = view.paint.measureText(shown)
                        if (width > innerWidth + 1) problems += "$what: hint ${width.roundToInt()} px wide in $innerWidth px"
                    } else if (layout == null) {
                        problems += "$what: not laid out"
                    } else {
                        for (line in 0 until layout.lineCount) {
                            if (layout.getEllipsisCount(line) > 0) problems += "$what: line ${line + 1} is cut with an ellipsis"
                            val width = layout.getLineWidth(line)
                            if (width > innerWidth + 1) problems += "$what: line ${line + 1} ${width.roundToInt()} px wide in $innerWidth px"
                        }
                        if (layout.height > innerHeight + 1) problems += "$what: ${layout.lineCount} lines ${layout.height} px high in $innerHeight px"
                    }
                    val at = location(view)
                    var parent = view.parent
                    while (parent is View) {
                        val outer = location(parent)
                        val across = at[0] < outer[0] || at[0] + view.width > outer[0] + parent.width
                        val down = !scrolls && (at[1] < outer[1] || at[1] + view.height > outer[1] + parent.height)
                        if (across || down) {
                            problems += "$what: ${view.width}x${view.height} px at ${at[0]},${at[1]} is cut by ${name(parent)} " +
                                "(${parent.width}x${parent.height} px at ${outer[0]},${outer[1]})"
                            break
                        }
                        parent = parent.parent
                    }
                }
            }
            if (view is ViewGroup) for (index in 0 until view.childCount) visit(view.getChildAt(index), scrolls || view is ScrollView)
        }
        visit(root, false)
        return problems
    }

    /** The cut text on the screen and on the settings sheet if it is open, after the next layout. */
    private fun Viewer.cutOnScreen(state: String): List<String> {
        waitFor("$state laid out") { activity ->
            !activity.window.decorView.isLayoutRequested && activity.settingsForTest?.window?.decorView?.isLayoutRequested != true
        }
        return onActivity { activity ->
            cutText(activity.window.decorView) + (activity.settingsForTest?.let { cutText(it.window!!.decorView) } ?: emptyList())
        }.map { "$state: $it" }
    }

    /**
     * The main screen and the settings sheet on a phone 320 dp wide, the
     * narrowest Android allows, in [choice]: no text is cut. The title
     * counts too, so the app's name and a short file name must show whole.
     */
    private fun fitsIn320Dp(choice: LanguageChoice) {
        preferences.edit().putString("language", choice.key).commit()
        val density = context.resources.displayMetrics.density
        shell("wm size ${(320 * density).roundToInt()}x${(640 * density).roundToInt()}")
        val problems = mutableListOf<String>()
        Viewer.launch(Intent(Intent.ACTION_MAIN)).use { viewer ->
            viewer.waitFor("320 dp") { (it.window.decorView.width / density).roundToInt() == 320 }
            viewer.waitFor("the empty screen") { it.messageForTest != null }
            problems += viewer.cutOnScreen("the empty screen")
            viewer.openSettings()
            problems += viewer.cutOnScreen("the settings sheet")
        }
        Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
            viewer.waitForScan()
            problems += viewer.cutOnScreen("a semicolon file in Windows-1252")
            viewer.onActivity { it.findViewById<View>(R.id.find).performClick() }
            viewer.waitFor("the find bar") { it.findViewById<View>(R.id.find_bar).visibility == View.VISIBLE }
            problems += viewer.cutOnScreen("the find bar")
        }
        Viewer.view("file/xlsx/features.xlsx").use { viewer ->
            viewer.waitForScan()
            viewer.waitFor("the Sheet button") { it.findViewById<View>(R.id.sheet).visibility == View.VISIBLE }
            problems += viewer.cutOnScreen("a workbook")
        }
        Viewer.view("file/sort/shuffled-1000000.csv").use { viewer ->
            viewer.waitForScan()
            viewer.onActivity { it.findViewById<HeaderView>(R.id.header).listener!!.tapped(0) }
            viewer.waitFor("Cancel while sorting") { it.sortingForTest && it.findViewById<View>(R.id.sort_cancel).isLaidOut }
            problems += viewer.cutOnScreen("a sort in progress")
        }
        assertEquals("${choice.key} at 320 dp", emptyList<String>(), problems)
    }

    @Test
    fun chineseFitsIn320Dp() = fitsIn320Dp(LanguageChoice.CHINESE_SIMPLIFIED)

    @Test
    fun japaneseFitsIn320Dp() = fitsIn320Dp(LanguageChoice.JAPANESE)
}
