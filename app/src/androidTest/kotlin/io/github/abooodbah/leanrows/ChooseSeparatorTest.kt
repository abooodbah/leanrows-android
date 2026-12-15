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
 * More > Separator, as in desktop LeanRows 0.8.0: comma, semicolon, tab or
 * pipe for an open CSV or TSV file. The file is read again with that
 * separator; it is not changed. Choosing the separator in use does nothing.
 */
@RunWith(AndroidJUnit4::class)
class ChooseSeparatorTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun Viewer.status() = onActivity { it.statusForTest }

    private fun Viewer.openMore() {
        onActivity { it.findViewById<Button>(R.id.more).performClick() }
        waitFor("the More menu") { it.popupForTest != null }
    }

    private fun Viewer.item(id: Int) = onActivity { it.popupForTest!!.menu.findItem(id) }

    private fun Viewer.openSeparators() {
        openMore()
        val item = item(R.id.choose_separator)
        assertNotNull("More > Separator", item)
        assertTrue("More > Separator is enabled", item.isEnabled)
        onActivity { it.popupForTest!!.menu.performIdentifierAction(R.id.choose_separator, 0) }
        waitFor("the separators") { it.dialogForTest?.isShowing == true }
    }

    private fun Viewer.dialogItems(): List<String> = onActivity { activity ->
        val list = activity.dialogForTest!!.listView
        (0 until list.adapter.count).map { list.adapter.getItem(it).toString() }
    }

    private fun Viewer.checkedItem(): Int = onActivity { it.dialogForTest!!.listView.checkedItemPosition }

    /** More > Separator, then [separator]; waits until the file is read again with it. */
    private fun Viewer.choose(separator: Separator) {
        openSeparators()
        onActivity { activity ->
            val list = activity.dialogForTest!!.listView
            val index = separator.ordinal
            list.performItemClick(list.getChildAt(index) ?: list, index, list.adapter.getItemId(index))
        }
        waitFor("the file read with $separator") { it.tableForTest?.format?.separator == separator }
    }

    @Test
    fun theSeparatorListShowsTheFourWithTheOneInUseChecked() = Viewer.view("file/desktop/inline-semicolon.csv").use { viewer ->
        viewer.waitForScan()
        viewer.openSeparators()
        assertEquals(listOf("Comma (,)", "Semicolon (;)", "Tab", "Pipe (|)"), viewer.dialogItems())
        assertEquals(1, viewer.checkedItem())
    }

    /** The desktop engine's test: a chosen separator replaces the detected one. */
    @Test
    fun aChosenSeparatorReplacesTheDetectedOne() = Viewer.view("file/desktop/inline-semicolon.csv").use { viewer ->
        viewer.waitForScan()
        viewer.choose(Separator.COMMA)
        viewer.waitForScan()
        assertEquals("Row 1: name;price;note", viewer.rowText(0))
        assertEquals(listOf("Column 1", "Column 2"), viewer.onActivity { it.stateForTest?.columns?.titles })
        // The comma is CSV's own separator, so the status does not name it.
        assertEquals("4 rows · CSV", viewer.status())

        viewer.choose(Separator.PIPE)
        viewer.waitForScan()
        assertEquals("Row 2: apple;1,50;\"a;b\"", viewer.rowText(1))
        assertTrue(viewer.status(), viewer.status().startsWith("4 rows · CSV · Separator: pipe (chosen)"))
    }

    @Test
    fun aTsvFileCanBeReadWithAnotherSeparator() = Viewer.view("file/desktop/inline-semicolon.tsv").use { viewer ->
        viewer.waitForScan()
        viewer.choose(Separator.SEMICOLON)
        viewer.waitForScan()
        assertEquals("Row 1: a, b\\tc", viewer.rowText(0))
        assertEquals("1 row · TSV · Separator: semicolon (chosen)", viewer.status())
    }

    @Test
    fun choosingTheSeparatorInUseDoesNothing() = Viewer.view("file/desktop/inline-semicolon.csv").use { viewer ->
        viewer.waitForScan()
        val table = viewer.onActivity { it.tableForTest }
        viewer.openSeparators()
        viewer.onActivity { activity ->
            val list = activity.dialogForTest!!.listView
            list.performItemClick(list.getChildAt(1) ?: list, 1, list.adapter.getItemId(1))
        }
        viewer.waitFor("the list to close") { it.dialogForTest?.isShowing != true }
        assertSame(table, viewer.onActivity { it.tableForTest })
        assertTrue(viewer.status(), viewer.status().startsWith("3 rows · CSV · Separator: semicolon (detected)"))
    }

    /** Text lines and Excel sheets have no separator to choose. */
    @Test
    fun linesAndSheetsHaveNoSeparatorToChoose() {
        for (path in listOf("file/desktop/document-smoke.log", "file/xlsx/features.xlsx")) {
            Viewer.view(path).use { viewer ->
                viewer.waitForScan()
                viewer.openMore()
                val item = viewer.item(R.id.choose_separator)
                assertNotNull("$path: More > Separator", item)
                assertFalse("$path: More > Separator is greyed", item.isEnabled)
            }
        }
    }

    @Test
    fun aLargeFileIsReadAgainWithTheChosenSeparatorAndKeepsItWhenRotated() =
        Viewer.view("file/separator/semicolon-200000.csv").use { viewer ->
            viewer.waitForScan(120_000)
            viewer.choose(Separator.COMMA)
            viewer.waitForScan(120_000)
            assertEquals(200_001L, viewer.onActivity { it.tableForTest?.rowCount })
            viewer.onActivity { it.listForTest.scrollToPosition(200_000) }
            val last = viewer.rowText(200_000)
            val expected = viewer.onActivity { it.tableForTest!!.rows(200_000, 1).single() }
            assertEquals(listOf("199999;Shop 199999", " Main St;-12", "99;EUR"), expected.cells)
            assertEquals("Row 200001: " + expected.cells.joinToString(", "), last)
            val activity = viewer.onActivity { it }
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            instrumentation.waitForIdleSync()
            viewer.waitFor("landscape") { it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            instrumentation.waitForIdleSync()
            viewer.waitFor("portrait") { it.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
            assertTrue("the same activity", viewer.onActivity { it } === activity)
            assertEquals(Separator.COMMA, viewer.onActivity { it.tableForTest?.format?.separator })
            assertEquals("200,001 rows · CSV", viewer.status())
        }

    /** The quote that never closes is data once the pipe splits the file, and opens a field again with the semicolon. */
    @Test
    fun anUnterminatedQuoteComesAndGoesWithTheSeparator() = Viewer.view("file/separator/malformed-semicolon.csv").use { viewer ->
        viewer.waitForScan()
        viewer.choose(Separator.PIPE)
        viewer.waitForScan()
        assertEquals(4L, viewer.onActivity { it.tableForTest?.rowCount })
        assertFalse(viewer.status(), viewer.status().contains("ends inside a quoted field"))
        assertEquals("Row 3: 2;\"open", viewer.rowText(2))
        viewer.choose(Separator.SEMICOLON)
        viewer.waitForScan()
        assertEquals(3L, viewer.onActivity { it.tableForTest?.rowCount })
        assertTrue(viewer.status(), viewer.status().startsWith("3 rows · CSV · Separator: semicolon (chosen)"))
        assertTrue(viewer.status(), viewer.status().contains("ends inside a quoted field"))
    }
}
