package io.github.abooodbah.leanrows

import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.widget.Button
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Windows-1252 text, as in desktop LeanRows 0.8.0: a file whose first 64 KiB
 * are not UTF-8 and hold no UTF-8 character of two or more bytes is read as
 * Windows-1252, and the status line says so. Cells, Copy row, the screen
 * reader names, Find and sorting use the decoded text. The files come
 * through a content provider in another package, as other apps share them.
 */
@RunWith(AndroidJUnit4::class)
class EncodingTableTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun Viewer.status() = onActivity { it.statusForTest }

    private fun Viewer.find(text: String) = onActivity {
        if (it.findViewById<EditText>(R.id.find_text).isShown.not()) it.findViewById<Button>(R.id.find).performClick()
        it.findViewById<EditText>(R.id.find_text).setText(text)
        it.findViewById<Button>(R.id.find_next).performClick()
    }

    /** "Row N" of the row shown at [position]. */
    private fun Viewer.numberAt(position: Int): Int = rowText(position).substringAfter("Row ").substringBefore(":").toInt()

    /** Taps the middle of [column] in the row shown at [position] and waits for the cell dialog. */
    private fun Viewer.tapCell(position: Int, column: Int) {
        rowText(position)
        val (x, y) = onActivity { activity ->
            val row = activity.listForTest.findViewHolderForAdapterPosition(position)!!.itemView
            val state = activity.stateForTest!!
            val columns = state.columns
            val location = IntArray(2).also { row.getLocationOnScreen(it) }
            val x = location[0] + columns.rowNumberWidth + (0 until column).sumOf { columns.widths[it].toDouble() }.toFloat() +
                minOf(columns.widths[column], row.width - columns.rowNumberWidth) / 2 - state.offsetX
            x to (location[1] + row.height / 2f)
        }
        tap(x, y)
        waitFor("the cell") { it.dialogForTest?.isShowing == true }
    }

    private fun Viewer.copyRow(): String? {
        val button = onActivity { it.dialogForTest!!.getButton(AlertDialog.BUTTON_NEUTRAL) }
        onActivity { button.performClick() }
        Focus.ensure()
        return onActivity { it.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString() }
    }

    /** The desktop engine's Windows-1252 file: letters, curly quotes and the euro sign; the undefined byte 0x81 stays an escape. */
    @Test
    fun aWindows1252CsvShowsItsLettersAndTheStatusSaysSo() = Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
        viewer.waitForScan()
        // rowText is the row's screen reader name.
        assertEquals("Row 2: Ren\u00E9, Z\u00FCrich", viewer.rowText(1))
        assertEquals("Row 3: \u201Cq\u201D, \u20AC 5", viewer.rowText(2))
        assertEquals("Row 4: odd, \\x81", viewer.rowText(3))
        assertEquals("4 rows · CSV · Separator: semicolon (detected) · Encoding: Windows-1252 (detected)", viewer.status())
        viewer.tapCell(1, 1)
        assertEquals("2\tRen\u00E9\tZ\u00FCrich", viewer.copyRow())
    }

    /** A log whose only byte past ASCII is not UTF-8: desktop 0.8.0 reads it as Windows-1252, where 0.3.0 showed \xFF. */
    @Test
    fun aTextFileThatIsNotUtf8IsReadAsWindows1252() = Viewer.view("file/desktop/inline-invalid-utf8.log").use { viewer ->
        viewer.waitForScan()
        assertEquals("Row 2: bad\u00FFtail", viewer.rowText(1))
        assertEquals("2 rows · text lines · Encoding: Windows-1252 (detected)", viewer.status())
    }

    /** Find writes the query in Windows-1252, and says so when a character has no byte there. */
    @Test
    fun findLooksForTheWindows1252BytesAndSaysWhenItCannot() = Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
        viewer.waitForScan()
        viewer.rowText(0)
        viewer.find("z\u00FCrich")
        viewer.waitFor("the match") { it.stateForTest?.highlightedRow == 1L }
        assertEquals("\u201Cz\u00FCrich\u201D in row 2", viewer.status())
        viewer.find("\u20AC 5")
        viewer.waitFor("the euro sign") { it.stateForTest?.highlightedRow == 2L }
        viewer.find("\u015D")
        viewer.waitFor("the refusal") { it.statusForTest.startsWith("Find cannot") }
        assertEquals("Find cannot search for \u015D: the file is read as Windows-1252, which has no such character.", viewer.status())
        // The last match stays where it was.
        assertEquals(2L, viewer.onActivity { it.stateForTest?.highlightedRow })
    }

    /**
     * Text order compares the decoded characters: the undefined byte 0x81
     * (U+0081) comes before the euro sign (byte 0x80, U+20AC). Byte order
     * would give rows 2, 1, 3, 4.
     */
    @Test
    fun sortingComparesTheDecodedText() = Viewer.view("file/desktop/inline-windows-1252.csv").use { viewer ->
        viewer.waitForScan()
        viewer.rowText(0)
        viewer.onActivity { it.findViewById<Button>(R.id.more).performClick() }
        viewer.waitFor("the More menu") { it.popupForTest != null }
        viewer.onActivity { it.popupForTest!!.menu.performIdentifierAction(R.id.sort_by, 0) }
        viewer.waitFor("the columns") { it.dialogForTest?.isShowing == true }
        viewer.onActivity { activity ->
            val list = activity.dialogForTest!!.listView
            list.performItemClick(list.getChildAt(1) ?: list, 1, list.adapter.getItemId(1))
        }
        viewer.waitFor("the sort to finish") { it.sortedForTest != null && !it.sortingForTest }
        assertEquals(listOf(2, 1, 4, 3), (0 until 4).map { viewer.numberAt(it) })
        assertEquals("Row 3: \u201Cq\u201D, \u20AC 5", viewer.rowText(3))
    }

    /** Two hundred thousand rows: the encoding comes from the first 64 KiB, and the text stays decoded after a rotation. */
    @Test
    fun aLargeWindows1252FileScrollsToItsLastRowAndKeepsItsTextWhenRotated() =
        Viewer.view("file/encoding/windows-1252-200000.csv").use { viewer ->
            viewer.waitForScan(120_000)
            assertEquals(200_001L, viewer.onActivity { it.tableForTest?.rowCount })
            assertEquals("Row 2: 0, Z\u00FCrich 0, \u20AC 12,00", viewer.rowText(1))
            viewer.onActivity { it.listForTest.scrollToPosition(200_000) }
            assertEquals("Row 200001: 199999, Z\u00FCrich 199999, \u20AC 12,99", viewer.rowText(200_000))
            val activity = viewer.onActivity { it }
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            instrumentation.waitForIdleSync()
            viewer.waitFor("landscape") { it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            instrumentation.waitForIdleSync()
            viewer.waitFor("portrait") { it.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
            assertTrue("the same activity", viewer.onActivity { it } === activity)
            assertEquals("Row 200001: 199999, Z\u00FCrich 199999, \u20AC 12,99", viewer.rowText(200_000))
            assertEquals(
                "200,001 rows · CSV · Separator: semicolon (detected) · Encoding: Windows-1252 (detected)",
                viewer.status(),
            )
        }

    /** A quote that never closes in a Windows-1252 file: the rest is one field, and the status says so. */
    @Test
    fun anUnterminatedQuoteInAWindows1252FileIsReported() = Viewer.view("file/encoding/malformed-1252.csv").use { viewer ->
        viewer.waitForScan()
        assertEquals(3L, viewer.onActivity { it.tableForTest?.rowCount })
        assertEquals("Row 2: 1, caf\u00E9", viewer.rowText(1))
        assertTrue(viewer.rowText(2), viewer.rowText(2).startsWith("Row 3: 2, open \u00E9"))
        val status = viewer.status()
        assertTrue(status, status.startsWith("3 rows · CSV · Separator: semicolon (detected) · Encoding: Windows-1252 (detected)"))
        assertTrue(status, status.contains("ends inside a quoted field"))
    }
}
