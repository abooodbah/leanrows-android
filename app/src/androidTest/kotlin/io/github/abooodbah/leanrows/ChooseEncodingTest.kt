package io.github.abooodbah.leanrows

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.widget.Button
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * More > Encoding, as in desktop LeanRows 0.8.0: UTF-8 or Windows-1252 for
 * an open text file. The file is read again in that encoding; it is not
 * changed. A chosen encoding and a chosen separator each stay when the other
 * is chosen.
 */
@RunWith(AndroidJUnit4::class)
class ChooseEncodingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun Viewer.status() = onActivity { it.statusForTest }

    private fun Viewer.openMore() {
        onActivity { it.findViewById<Button>(R.id.more).performClick() }
        waitFor("the More menu") { it.popupForTest != null }
    }

    private fun Viewer.item(id: Int) = onActivity { it.popupForTest!!.menu.findItem(id) }

    /** More > [id], then waits for its list. */
    private fun Viewer.openList(id: Int) {
        openMore()
        val item = item(id)
        assertNotNull("the More item", item)
        assertTrue("the More item is enabled", item.isEnabled)
        onActivity { it.popupForTest!!.menu.performIdentifierAction(id, 0) }
        waitFor("the list") { it.dialogForTest?.isShowing == true }
    }

    private fun Viewer.dialogItems(): List<String> = onActivity { activity ->
        val list = activity.dialogForTest!!.listView
        (0 until list.adapter.count).map { list.adapter.getItem(it).toString() }
    }

    private fun Viewer.checkedItem(): Int = onActivity { it.dialogForTest!!.listView.checkedItemPosition }

    private fun Viewer.click(index: Int) = onActivity { activity ->
        val list = activity.dialogForTest!!.listView
        list.performItemClick(list.getChildAt(index) ?: list, index, list.adapter.getItemId(index))
    }

    /** More > Encoding, then [encoding]; waits until the file is read again in it. */
    private fun Viewer.choose(encoding: TextEncoding) {
        openList(R.id.choose_encoding)
        click(encoding.ordinal)
        waitFor("the file read in $encoding") { it.tableForTest?.format?.encoding == encoding }
        waitForScan()
    }

    /** More > Separator, then [separator]. */
    private fun Viewer.choose(separator: Separator) {
        openList(R.id.choose_separator)
        click(separator.ordinal)
        waitFor("the file read with $separator") { it.tableForTest?.format?.separator == separator }
        waitForScan()
    }

    @Test
    fun theEncodingListShowsBothWithTheOneInUseChecked() = Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
        viewer.waitForScan()
        viewer.openList(R.id.choose_encoding)
        assertEquals(listOf("UTF-8", "Windows-1252 (Western European)"), viewer.dialogItems())
        assertEquals(1, viewer.checkedItem())
    }

    /** The desktop engine's test: a chosen encoding replaces the detected one, and UTF-8 is not named. */
    @Test
    fun aChosenEncodingReplacesTheDetectedOne() = Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
        viewer.waitForScan()
        viewer.choose(TextEncoding.UTF8)
        assertEquals("Row 2: Ren\\xE9, Z\\xFCrich", viewer.rowText(1))
        assertEquals("4 rows · CSV · Separator: semicolon (detected)", viewer.status())
        viewer.choose(TextEncoding.WINDOWS_1252)
        assertEquals("Row 2: Ren\u00E9, Z\u00FCrich", viewer.rowText(1))
        assertEquals("4 rows · CSV · Separator: semicolon (detected) · Encoding: Windows-1252 (chosen)", viewer.status())
    }

    /** The desktop engine's test: a mostly UTF-8 file read as Windows-1252 shows each byte as a character. */
    @Test
    fun aUtf8FileCanBeReadAsWindows1252() = Viewer.view("file/desktop/inline-utf8-bad-byte.csv").use { viewer ->
        viewer.waitForScan()
        viewer.choose(TextEncoding.WINDOWS_1252)
        assertEquals("Row 1: caf\u00C3\u00A9, ok", viewer.rowText(0))
        assertEquals("Row 2: bad\u00FF, x", viewer.rowText(1))
        assertEquals("2 rows · CSV · Encoding: Windows-1252 (chosen)", viewer.status())
    }

    @Test
    fun choosingTheEncodingInUseDoesNothing() = Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
        viewer.waitForScan()
        val table = viewer.onActivity { it.tableForTest }
        viewer.openList(R.id.choose_encoding)
        viewer.click(1)
        viewer.waitFor("the list to close") { it.dialogForTest?.isShowing != true }
        assertSame(table, viewer.onActivity { it.tableForTest })
        assertTrue(viewer.status(), viewer.status().endsWith("Encoding: Windows-1252 (detected)"))
    }

    /** Text lines have an encoding but no separator; Excel sheets have neither. */
    @Test
    fun linesHaveAnEncodingAndSheetsDoNot() {
        Viewer.view("file/desktop/inline-windows-1252.log").use { viewer ->
            viewer.waitForScan()
            viewer.choose(TextEncoding.UTF8)
            assertEquals("Row 1: caf\\xE9 au lait", viewer.rowText(0))
            assertEquals("1 row · text lines", viewer.status())
        }
        Viewer.view("file/xlsx/features.xlsx").use { viewer ->
            viewer.waitForScan()
            viewer.openMore()
            val item = viewer.item(R.id.choose_encoding)
            assertNotNull("More > Encoding", item)
            assertFalse("More > Encoding is greyed for a sheet", item.isEnabled)
        }
    }

    /** Each choice stays when the other is made, as Reload keeps both on the desktop. */
    @Test
    fun theSeparatorAndTheEncodingStayWhenTheOtherIsChosen() = Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
        viewer.waitForScan()
        viewer.choose(Separator.PIPE)
        assertEquals("Row 2: Ren\u00E9;Z\u00FCrich", viewer.rowText(1))
        assertEquals("4 rows · CSV · Separator: pipe (chosen) · Encoding: Windows-1252 (detected)", viewer.status())
        viewer.choose(TextEncoding.UTF8)
        assertEquals("Row 2: Ren\\xE9;Z\\xFCrich", viewer.rowText(1))
        assertEquals("4 rows · CSV · Separator: pipe (chosen)", viewer.status())
        viewer.choose(TextEncoding.WINDOWS_1252)
        viewer.choose(Separator.SEMICOLON)
        assertEquals("Row 2: Ren\u00E9, Z\u00FCrich", viewer.rowText(1))
        assertEquals("4 rows · CSV · Separator: semicolon (chosen) · Encoding: Windows-1252 (chosen)", viewer.status())
    }

    @Test
    fun aLargeFileIsReadAgainInTheChosenEncodingAndKeepsItWhenRotated() =
        Viewer.view("file/encoding/windows-1252-200000.csv").use { viewer ->
            viewer.waitForScan(120_000)
            viewer.openList(R.id.choose_encoding)
            viewer.click(0)
            viewer.waitFor("the file read as UTF-8") { it.tableForTest?.format?.encoding == TextEncoding.UTF8 }
            viewer.waitForScan(120_000)
            assertEquals(200_001L, viewer.onActivity { it.tableForTest?.rowCount })
            viewer.onActivity { it.listForTest.scrollToPosition(200_000) }
            assertEquals("Row 200001: 199999, Z\\xFCrich 199999, \\x80 12,99", viewer.rowText(200_000))
            val activity = viewer.onActivity { it }
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            instrumentation.waitForIdleSync()
            viewer.waitFor("landscape") { it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            instrumentation.waitForIdleSync()
            viewer.waitFor("portrait") { it.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
            assertTrue("the same activity", viewer.onActivity { it } === activity)
            assertEquals("Row 200001: 199999, Z\\xFCrich 199999, \\x80 12,99", viewer.rowText(200_000))
            assertEquals("200,001 rows · CSV · Separator: semicolon (detected)", viewer.status())
        }

    /** A quote that never closes stays reported in either encoding. */
    @Test
    fun anUnterminatedQuoteStaysReportedInTheOtherEncoding() = Viewer.view("file/encoding/malformed-1252.csv").use { viewer ->
        viewer.waitForScan()
        viewer.choose(TextEncoding.UTF8)
        assertEquals("Row 2: 1, caf\\xE9", viewer.rowText(1))
        val status = viewer.status()
        assertTrue(status, status.startsWith("3 rows · CSV · Separator: semicolon (detected)\n"))
        assertTrue(status, status.contains("ends inside a quoted field"))
    }
}
