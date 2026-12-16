package io.github.abooodbah.leanrows

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.ceil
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

    /** Runs [command] and waits for it to finish, so a size change has happened when it returns. */
    private fun shell(command: String): String {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { it.readText() }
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

    /** The phone's own first language, as Android gives it to the app. */
    private val phoneLanguage: String get() = Resources.getSystem().configuration.locales[0].toLanguageTag()

    /** The app's text in the phone's own language, as the System choice shows it. */
    private val phoneWords: Resources get() = resourcesFor(phoneLanguage)

    /**
     * CI runs the System tests again on emulators set to zh-CN, ja-JP and
     * zh-SG, and names the language in the `phoneLanguage` argument. This
     * checks that the emulator really is in it, so those runs test what
     * they claim. Without the argument there is nothing to check.
     */
    @Test
    fun thePhoneIsInTheLanguageTheRunAskedFor() {
        val asked = InstrumentationRegistry.getArguments().getString("phoneLanguage")
        assumeTrue("no phoneLanguage argument", asked != null)
        assertEquals(asked, phoneLanguage)
    }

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

    /** The ids of the toolbar buttons that gave way. */
    private fun Viewer.gaveWay(): List<Int> = onActivity { activity -> activity.findViewById<ToolbarLayout>(R.id.toolbar).gaveWay.map { it.id } }

    /**
     * Opens the settings sheet as a user would: with its button, or from
     * the More menu when the button gave way on a narrow screen.
     */
    private fun Viewer.openSettings() {
        if (onActivity { it.findViewById<View>(R.id.settings).isShown }) {
            onActivity { it.findViewById<View>(R.id.settings).performClick() }
        } else {
            onActivity { it.findViewById<View>(R.id.more).performClick() }
            waitFor("the More menu") { it.popupForTest != null }
            onActivity { activity ->
                val popup = activity.popupForTest!!
                assertTrue("Settings in the More menu", popup.menu.findItem(R.id.settings) != null)
                popup.menu.performIdentifierAction(R.id.settings, 0)
                popup.dismiss()
            }
        }
        waitFor("the settings sheet") { it.settingsForTest?.isShowing == true }
    }

    /** The table's column titles once the first rows have been read. */
    private fun Viewer.titles(): List<String> {
        waitFor("the column titles") { it.stateForTest?.columns?.titles?.isNotEmpty() == true }
        return onActivity { it.stateForTest!!.columns.titles }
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
        viewer.titles()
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
            assertEquals("列 1", viewer.titles()[0])
            viewer.openSettings()
            assertTrue(viewer.onActivity { it.settingsForTest!!.findViewById<RadioButton>(R.id.language_japanese).isChecked })
        }
    }

    /**
     * A chosen language stays when the phone turns, which the app handles
     * without starting again, and a broken file's screen is in it too.
     */
    @Test
    fun aChosenLanguageStaysWhenThePhoneTurnsAndForABrokenFile() {
        Viewer.view("file/desktop/weather-stations.csv").use { viewer ->
            viewer.waitForScan()
            viewer.titles()
            // Sorted, so the status line has words in it.
            viewer.onActivity { it.findViewById<HeaderView>(R.id.header).listener!!.tapped(1) }
            viewer.waitFor("the sort") { it.sortedForTest != null }
            viewer.openSettings()
            viewer.choose(R.id.language_japanese, LanguageChoice.JAPANESE)
            viewer.onActivity { it.settingsForTest!!.dismiss() }
            viewer.onActivity { it.listForTest.scrollToPosition(150) }
            viewer.rowText(150)
            val first = viewer.firstVisible()
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            viewer.waitFor("landscape") { it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
            viewer.waitFor("the rows laid out again") { !it.window.decorView.isLayoutRequested }
            assertEquals("検索", viewer.buttonText(R.id.find))
            assertEquals("列 1", viewer.titles()[0])
            assertTrue(viewer.onActivity { it.statusForTest }, viewer.onActivity { it.statusForTest }.contains("テキスト"))
            assertTrue("first row ${viewer.firstVisible()}, was $first", abs(viewer.firstVisible() - first) <= 2)
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
        }
        Viewer.view("file/xlsx-hostile/truncated.xlsx").use { viewer ->
            viewer.waitFor("a message") { it.messageForTest != null }
            assertEquals(LanguageChoice.JAPANESE, viewer.onActivity { it.languageForTest })
            assertEquals("データ ファイルを開く", viewer.buttonText(R.id.message_open))
        }
    }

    /**
     * Settings saved by 0.3.0 have a theme and a zoom but no language, and
     * a name the app does not know is read as System: the app follows the
     * phone. On an English phone nothing changes; on a Chinese or Japanese
     * phone (the CI runs above) the app is in that language.
     */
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
                assertEquals(phoneWords.getString(R.string.find), viewer.buttonText(R.id.find))
                assertEquals(phoneWords.getString(R.string.data_column, "1"), viewer.titles()[0])
                // System: the activity keeps the resources Android picked for the phone.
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
                    // One line each, so the whole list shows in the test log.
                    val what = "${name(view)} \"${shown.replace('\n', ' ').take(48)}\""
                    val innerWidth = view.width - view.compoundPaddingLeft - view.compoundPaddingRight
                    val innerHeight = view.height - view.compoundPaddingTop - view.compoundPaddingBottom
                    val layout = view.layout
                    if (view.text.isEmpty()) {
                        val width = view.paint.measureText(shown)
                        if (width > innerWidth + 1) problems += "$what: hint ${width.roundToInt()} px wide in $innerWidth px"
                    } else if (layout == null) {
                        problems += "$what: not laid out"
                    } else {
                        // A file name in the title is shortened in the middle, as in English,
                        // but keeps some room; the app's name shows whole.
                        val fileName = view.id == R.id.title && shown != view.resources.getString(R.string.app_name)
                        val minimum = minOf(view.paint.measureText(shown), 64 * view.resources.displayMetrics.density)
                        if (fileName && innerWidth + 1 < minimum) problems += "$what: $innerWidth px for a file name"
                        for (line in 0 until layout.lineCount) {
                            if (fileName) {
                                // A single-line layout reports the whole name's width even when it
                                // draws it shortened, so a name wider than its room needs the ellipsis.
                                problems += titleCut(view).map { "$what: $it" }
                                break
                            }
                            if (layout.getEllipsisCount(line) > 0) problems += "$what: line ${line + 1} is cut with an ellipsis"
                            // Without the spaces at the end of a wrapped line, which are not drawn.
                            val width = layout.getLineMax(line)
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

    /**
     * The cut text on the screen and on the settings sheet if it is open,
     * after the next layout, and the toolbar buttons that gave way but are
     * missing from the More menu.
     */
    private fun Viewer.cutOnScreen(state: String): List<String> {
        waitFor("$state laid out") { activity ->
            !activity.window.decorView.isLayoutRequested && activity.settingsForTest?.window?.decorView?.isLayoutRequested != true
        }
        val cut = onActivity { activity ->
            cutText(activity.window.decorView) + (activity.settingsForTest?.let { cutText(it.window!!.decorView) } ?: emptyList())
        }
        return (cut + missingFromMore()).map { "$state: $it" }.onEach { Log.w("LeanRows", "320 dp: $it") }
    }

    /** Buttons that gave way and that the More menu does not offer. The theme is in the settings sheet. */
    private fun Viewer.missingFromMore(): List<String> {
        val gaveWay = gaveWay().filter { it != R.id.theme }
        if (gaveWay.isEmpty() || onActivity { it.settingsForTest?.isShowing == true }) return emptyList()
        onActivity { it.findViewById<View>(R.id.more).performClick() }
        waitFor("the More menu") { it.popupForTest != null }
        val missing = onActivity { activity ->
            val popup = activity.popupForTest!!
            val missing = gaveWay.filter { popup.menu.findItem(it) == null }
            popup.dismiss()
            missing
        }
        waitFor("the More menu to close") { it.popupForTest == null }
        return missing.map { "button ${context.resources.getResourceEntryName(it)} gave way and is not in the More menu" }
    }

    /**
     * The main screen and the settings sheet on a phone 320 dp wide, the
     * narrowest Android allows, in [choice]: no text is cut, and toolbar
     * buttons that gave way are in the More menu. The app's name in the
     * title shows whole; a file name may be shortened in the middle, as in
     * English, but keeps at least 64 dp.
     */
    private fun fitsIn320Dp(choice: LanguageChoice) {
        preferences.edit().putString("language", choice.key).commit()
        val density = context.resources.displayMetrics.density
        val size = "${(320 * density).roundToInt()}x${(640 * density).roundToInt()}"
        shell("wm size $size")
        val problems = mutableListOf<String>()
        Viewer.launch(Intent(Intent.ACTION_MAIN)).use { viewer ->
            try {
                viewer.waitFor("320 dp") { (it.window.decorView.width / density).roundToInt() == 320 }
            } catch (error: AssertionError) {
                val width = viewer.onActivity { it.window.decorView.width }
                throw AssertionError("${error.message}; asked for $size, the window is $width px wide at $density px a dp; ${shell("wm size").trim()}")
            }
            viewer.waitFor("the empty screen") { it.messageForTest != null }
            problems += viewer.cutOnScreen("the empty screen")
            viewer.openSettings()
            problems += viewer.cutOnScreen("the settings sheet")
        }
        Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
            viewer.waitForScan()
            viewer.titles()
            problems += viewer.cutOnScreen("a semicolon file in Windows-1252")
            viewer.onActivity { it.findViewById<View>(R.id.find).performClick() }
            viewer.waitFor("the find bar") { it.findViewById<View>(R.id.find_bar).visibility == View.VISIBLE }
            problems += viewer.cutOnScreen("the find bar")
        }
        Viewer.view("file/xlsx/features.xlsx").use { viewer ->
            viewer.waitForScan()
            viewer.titles()
            val sheet = viewer.onActivity { it.findViewById<View>(R.id.sheet) }
            viewer.waitFor("the Sheet button or its More item") { sheet.isShown || sheet in it.findViewById<ToolbarLayout>(R.id.toolbar).gaveWay }
            problems += viewer.cutOnScreen("a workbook")
        }
        Viewer.view("file/sort/shuffled-1000000.csv").use { viewer ->
            viewer.waitForScan()
            viewer.onActivity { it.findViewById<HeaderView>(R.id.header).listener!!.tapped(0) }
            viewer.waitFor("Cancel while sorting") { it.sortingForTest && it.findViewById<View>(R.id.sort_cancel).isLaidOut }
            problems += viewer.cutOnScreen("a sort in progress")
        }
        // One problem a line, so the CI summary shows each.
        assertTrue("${choice.key} at 320 dp, ${problems.size} problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /**
     * How [title] cuts a file name that is wider than its room: not at all
     * when the name fits or is shortened in the middle, as before 0.4.0.
     * Otherwise what the title's text and layout are, for the test log.
     */
    private fun titleCut(title: TextView): List<String> {
        val layout = title.layout ?: return listOf("not laid out")
        val room = title.width - title.compoundPaddingLeft - title.compoundPaddingRight
        val width = layout.getLineMax(0)
        val start = layout.getEllipsisStart(0)
        val count = layout.getEllipsisCount(0)
        val about = "${width.roundToInt()} px wide in $room px, ${title.text.javaClass.simpleName} in " +
            "${layout.javaClass.simpleName}, ellipsis $count characters from $start, ellipsized width ${layout.ellipsizedWidth}"
        // A layout shortened at the end reports the shortened width, so the place of the ellipsis is checked first.
        return when {
            count > 0 && (start == 0 || start + count >= title.text.length) -> listOf("not shortened in the middle: $about")
            count > 0 || width <= room + 1 -> emptyList()
            else -> listOf("cut at the side with no ellipsis: $about")
        }
    }

    /**
     * At the emulator's own width a long file name is shortened in the
     * middle with an ellipsis, as before 0.4.0, and not cut at the side by
     * the buttons.
     */
    @Test
    fun aLongFileNameIsShortenedInTheMiddleAtFullWidth() {
        Viewer.view("file/desktop/weather-stations.csv").use { viewer ->
            viewer.waitForScan()
            viewer.waitFor("the title laid out") { !it.window.decorView.isLayoutRequested }
            val title = viewer.onActivity { it.findViewById<TextView>(R.id.title) }
            val (name, room, width) = viewer.onActivity {
                Triple(title.text.toString(), title.width - title.compoundPaddingLeft - title.compoundPaddingRight, title.paint.measureText(title.text.toString()))
            }
            assertEquals("weather-stations.csv", name)
            assertTrue("the name is $width px wide and has $room px, so this checks nothing", width > room + 1)
            assertEquals(emptyList<String>(), viewer.onActivity { titleCut(title) })
        }
    }

    /**
     * The buttons give way again when the title changes. On a toolbar just
     * too narrow for the app's name and every button, one button gives way
     * on the empty screen; when a file opens on the same screen its name
     * needs only 64 dp, and the button comes back.
     */
    @Test
    fun aButtonThatGaveWayToTheAppsNameComesBackForAFileName() {
        preferences.edit().putString("language", LanguageChoice.ENGLISH.key).commit()
        val density = context.resources.displayMetrics.density
        // Widths at the emulator's own size, where nothing gives way.
        val (buttons, outside, appName) = Viewer.launch(Intent(Intent.ACTION_MAIN)).use { viewer ->
            viewer.waitFor("the empty screen") { it.messageForTest != null && !it.window.decorView.isLayoutRequested }
            assertEquals(emptyList<Int>(), viewer.gaveWay())
            viewer.onActivity { activity ->
                val toolbar = activity.findViewById<ToolbarLayout>(R.id.toolbar)
                val title = activity.findViewById<TextView>(R.id.title)
                var buttons = 0
                for (index in 1 until toolbar.childCount) {
                    val button = toolbar.getChildAt(index)
                    if (button.visibility != View.VISIBLE) continue
                    val params = button.layoutParams as LinearLayout.LayoutParams
                    buttons += button.width + params.leftMargin + params.rightMargin
                }
                val appName = ceil(title.paint.measureText(title.text.toString())).toInt() + title.compoundPaddingLeft + title.compoundPaddingRight
                // The screen's width outside the toolbar's room for the title and the buttons.
                Triple(buttons, activity.window.decorView.width - toolbar.width + toolbar.paddingLeft + toolbar.paddingRight, appName)
            }
        }
        val fileName = (64 * density).roundToInt()
        assertTrue("the app's name is $appName px, so it does not need more room than a file name", appName > fileName + 8)
        val screenWidth = outside + buttons + (fileName + appName) / 2
        shell("wm size ${screenWidth}x${(640 * density).roundToInt()}")
        Viewer.launch(Intent(Intent.ACTION_MAIN)).use { viewer ->
            viewer.waitFor("$screenWidth px") { it.window.decorView.width == screenWidth }
            viewer.waitFor("the empty screen") { it.messageForTest != null && !it.window.decorView.isLayoutRequested }
            assertEquals("buttons that gave way to the app's name", 1, viewer.gaveWay().size)
            val open = Intent(Intent.ACTION_VIEW).setDataAndType(Viewer.uri("file/desktop/weather-stations.csv"), "text/csv")
            // The scenario finds its activity by the intent it started it with, so the
            // activity gets that intent back before the scenario closes it.
            val started = viewer.onActivity { it.intent }
            try {
                viewer.onActivity { instrumentation.callActivityOnNewIntent(it, open) }
                viewer.waitForScan()
                viewer.waitFor("the file's name laid out") {
                    it.findViewById<TextView>(R.id.title).text.toString() == "weather-stations.csv" && !it.window.decorView.isLayoutRequested
                }
                assertEquals("buttons that gave way to the file's name", emptyList<Int>(), viewer.gaveWay())
            } finally {
                viewer.onActivity { it.intent = started }
            }
        }
    }

    /**
     * In English at the emulator's own width, 411 dp, the screen is as
     * before: every toolbar button shows and the find bar is one row.
     */
    @Test
    fun englishAtFullWidthKeepsEveryButtonAndOneFindRow() {
        Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
            viewer.waitForScan()
            viewer.onActivity { it.findViewById<View>(R.id.find).performClick() }
            viewer.waitFor("the find bar laid out") { it.findViewById<View>(R.id.find_bar).isLaidOut && !it.window.decorView.isLayoutRequested }
            assertEquals(emptyList<Int>(), viewer.gaveWay())
            for (id in listOf(R.id.find, R.id.open, R.id.theme, R.id.settings, R.id.more)) {
                assertTrue(context.resources.getResourceEntryName(id), viewer.onActivity { it.findViewById<View>(id).isShown })
            }
            assertFalse(viewer.onActivity { it.findViewById<FindBarLayout>(R.id.find_bar).twoRows })
        }
    }

    /**
     * Which of the find bar's buttons, Match case and the toolbar's Find
     * button do not show a press at once when a finger touches them. On a
     * quick tap a press that waits is shown only when the finger lifts,
     * after the tap has started the search, so one more frame is drawn
     * while Find reads the file. Each touch is sent and read in one go on
     * the main thread, so the wait cannot run out in between.
     */
    private fun Viewer.pressesThatWait(): List<String> = onActivity { activity ->
        listOf(R.id.find_previous, R.id.find_next, R.id.find_close, R.id.match_case, R.id.find).mapNotNull { id ->
            val view = activity.findViewById<View>(id)
            val now = SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, view.width / 2f, view.height / 2f, 0)
            view.dispatchTouchEvent(down)
            val pressed = view.isPressed
            val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, view.width / 2f, view.height / 2f, 0)
            view.dispatchTouchEvent(cancel)
            down.recycle()
            cancel.recycle()
            if (pressed) null else "${context.resources.getResourceEntryName(id)} (shown ${view.isShown}, enabled ${view.isEnabled})"
        }
    }

    /**
     * The find bar shows a press at once, as the toolbar does and as the
     * find bar of 0.3.0 did, in one row and with Match case on a row of its
     * own. It is not a list that scrolls, so it has no reason to wait.
     */
    @Test
    fun theFindBarShowsAPressAtOnceInOneRowAndInTwo() {
        val density = context.resources.displayMetrics.density
        for ((language, narrow) in listOf(LanguageChoice.ENGLISH to false, LanguageChoice.JAPANESE to true)) {
            preferences.edit().putString("language", language.key).commit()
            shell(if (narrow) "wm size ${(320 * density).roundToInt()}x${(640 * density).roundToInt()}" else "wm size reset")
            Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
                if (narrow) viewer.waitFor("320 dp") { (it.window.decorView.width / density).roundToInt() == 320 }
                viewer.waitForScan()
                viewer.onActivity { it.findViewById<View>(R.id.find).performClick() }
                viewer.waitFor("the find bar laid out") { it.findViewById<View>(R.id.find_bar).isLaidOut && !it.window.decorView.isLayoutRequested }
                assertEquals("two rows", narrow, viewer.onActivity { it.findViewById<FindBarLayout>(R.id.find_bar).twoRows })
                assertEquals("${language.key}, two rows $narrow", emptyList<String>(), viewer.pressesThatWait())
            }
        }
    }

    @Test
    fun chineseFitsIn320Dp() = fitsIn320Dp(LanguageChoice.CHINESE_SIMPLIFIED)

    /** System at 320 dp: English here, and the phone's own language in the CI runs above. */
    @Test
    fun thePhonesOwnLanguageFitsIn320Dp() = fitsIn320Dp(LanguageChoice.SYSTEM)

    @Test
    fun japaneseFitsIn320Dp() = fitsIn320Dp(LanguageChoice.JAPANESE)
}
