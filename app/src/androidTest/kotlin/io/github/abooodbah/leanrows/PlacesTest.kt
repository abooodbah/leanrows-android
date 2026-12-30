package io.github.abooodbah.leanrows

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A file opens where the reader stopped, as on the desktop: the top row, the
 * first column in view and the sheet. The rows at the place are the first
 * ones shown.
 */
@RunWith(AndroidJUnit4::class)
class PlacesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val large = "file/generated/large-multiline.csv"

    private fun Viewer.scrollTo(row: Int, column: Int = 0) {
        waitForScan()
        rowText(firstVisible().coerceAtLeast(0))
        onActivity { activity ->
            (activity.listForTest.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(row, 0)
            val state = activity.stateForTest!!
            state.offsetX = state.columns.left(column)
            state.clampOffset()
        }
        waitFor("row $row at the top") { top(it) == row }
    }

    private fun top(activity: MainActivity) = (activity.listForTest.layoutManager as LinearLayoutManager).findFirstVisibleItemPosition()

    /** Waits for the first rows and gives the top one of the first screen that had any. */
    private fun Viewer.firstTop(): Int {
        var first = -1
        waitFor("rows") { activity ->
            first = top(activity)
            first >= 0
        }
        return first
    }

    private fun Viewer.left(): Int = onActivity { it.stateForTest!!.let { state -> state.columns.columnAt(state.offsetX) } }

    @Test fun aFileOpensAtItsRowAndColumn() {
        Viewer.view(large).use { it.scrollTo(70_001, column = 2) }
        Viewer.view(large, keepPlaces = true).use { viewer ->
            assertEquals("the first rows shown", 70_001, viewer.firstTop())
            assertTrue(viewer.rowText(70_001), viewer.rowText(70_001).startsWith("Row 70002: "))
            val left = viewer.left()
            // A table narrower than the screen has no column to come back to.
            val pans = viewer.onActivity { it.stateForTest!!.maxOffset > 0f }
            assertEquals(if (pans) viewer.onActivity { it.stateForTest!! }.let { state -> state.columns.columnAt(minOf(state.columns.left(2), state.maxOffset)) } else 0, left)
            // The rows above the place come too, and the scan changes nothing.
            viewer.waitForScan()
            assertEquals(70_001, viewer.firstVisible())
            assertEquals(100_001L, viewer.onActivity { it.tableForTest!!.rowCount })
            viewer.onActivity { it.listForTest.scrollToPosition(10) }
            assertTrue(viewer.rowText(10), viewer.rowText(10).startsWith("Row 11: "))
        }
    }

    @Test fun aWideFileOpensAtItsColumn() {
        val wide = "file/desktop/weather-stations.csv"
        Viewer.view(wide).use { it.scrollTo(900, column = 4) }
        Viewer.view(wide, keepPlaces = true).use { viewer ->
            assertEquals(900, viewer.firstTop())
            assertEquals(4, viewer.left())
        }
    }

    @Test fun anAppThatIsPausedAndKilledKeepsThePlace() {
        val viewer = Viewer.view(large)
        viewer.scrollTo(50_000)
        // Android may end the app any time after this, without another call.
        viewer.scenario.moveToState(Lifecycle.State.CREATED)
        val text = Viewer.placesFile.readText()
        assertTrue(text, text.contains(" 0 50000 0 "))
        viewer.close()
    }

    @Test fun theStoreHoldsNoNameAndNoText() {
        Viewer.view("file/desktop/weather-stations.csv").use { it.scrollTo(700) }
        val lines = Viewer.placesFile.readLines()
        assertEquals(1, lines.size)
        assertTrue(lines.single(), Regex("v1 [0-9a-f]{16} [0-9]+ 0{16}( [0-9]+){5} [0-9a-f]{16}").matches(lines.single()))
        assertEquals("only the store", listOf(MainActivity.PLACES_FILE), context.noBackupFilesDir.list()!!.filter { it.startsWith("places") })
    }

    @Test fun aWorkbookOpensAtItsSheet() {
        val path = "file/xlsx/features.xlsx"
        Viewer.view(path).use { viewer ->
            viewer.waitForScan()
            viewer.onActivity { it.findViewById<Button>(R.id.sheet).performClick() }
            viewer.waitFor("the sheet list") { it.dialogForTest?.isShowing == true }
            viewer.onActivity { it.dialogForTest!!.listView.let { list -> list.performItemClick(list.getChildAt(1) ?: list, 1, 1) } }
            viewer.waitFor("the Notes sheet") { it.statusForTest.contains("sheet Notes") && it.tableForTest?.scanned == true }
            viewer.rowText(0)
        }
        Viewer.view(path, keepPlaces = true).use { viewer ->
            viewer.waitForScan()
            assertTrue(viewer.onActivity { it.statusForTest }.contains("sheet Notes"))
        }
    }

    @Test fun aSortedViewIsNotAPlaceAndNoSortIsStarted() {
        Viewer.view(large).use { viewer ->
            viewer.scrollTo(30_000)
            val header = viewer.onActivity { it.findViewById<HeaderView>(R.id.header) }
            viewer.onActivity { header.listener!!.tapped(0) }
            viewer.waitFor("the sort", 60_000) { it.sortedForTest != null && !it.sortingForTest }
            viewer.onActivity { it.listForTest.scrollToPosition(99_000) }
            viewer.waitFor("the sorted rows") { top(it) > 90_000 }
        }
        Viewer.view(large, keepPlaces = true).use { viewer ->
            assertEquals(30_000, viewer.firstTop())
            assertTrue(viewer.onActivity { it.sortedForTest == null && !it.sortingForTest })
        }
    }

    @Test fun theSettingsForgetEveryPlaceTheOpenFilesToo() {
        Viewer.view(large).use { it.scrollTo(20_000) }
        Viewer.view(large, keepPlaces = true).use { viewer ->
            assertEquals(20_000, viewer.firstTop())
            viewer.onActivity { it.findViewById<View>(R.id.settings).performClick() }
            viewer.waitFor("the settings") { it.settingsForTest?.isShowing == true }
            assertEquals(context.getString(R.string.places_note), viewer.onActivity { it.settingsForTest!!.findViewById<TextView>(R.id.places_note).text.toString() })
            viewer.onActivity { it.settingsForTest!!.findViewById<Button>(R.id.places_forget).performClick() }
            assertEquals(context.getString(R.string.places_forgotten), viewer.onActivity { it.settingsForTest!!.findViewById<TextView>(R.id.places_note).text.toString() })
            assertFalse(Viewer.placesFile.exists())
            viewer.onActivity { it.settingsForTest!!.dismiss() }
        }
        assertFalse("closing the file does not bring its place back", Viewer.placesFile.exists())
        Viewer.view(large, keepPlaces = true).use { assertEquals(0, it.firstTop()) }
    }

    @Test fun aDamagedStoreDoesNotStopAFile() {
        Viewer.view(large).use { it.scrollTo(20_000) }
        Viewer.placesFile.writeBytes(ByteArray(300_000) { (it % 251).toByte() })
        Viewer.view(large, keepPlaces = true).use { viewer ->
            assertEquals(0, viewer.firstTop())
            assertTrue(viewer.rowText(0).startsWith("Row 1: "))
            viewer.scrollTo(300)
        }
        Viewer.view(large, keepPlaces = true).use { assertEquals(300, it.firstTop()) }
    }

    /** Remembers a row of the file near its end whose row start is not in the file any more. */
    private fun rememberUnfound(path: String, row: Long) {
        val store = PlaceStore(Viewer.placesFile)
        store.forgetAll()
        val head = context.contentResolver.openInputStream(Viewer.uri(path))!!.use { input ->
            ByteArray(FileKey.HEAD_BYTES).also { java.io.DataInputStream(input).readFully(it) }
        }
        store.save(FileKey.text(head), Place(row = row, anchorRow = row - 5, anchorOffset = 12_345, evidence = 1))
        store.finishWrites()
    }

    private val huge = "file/sort/shuffled-3000000.csv"

    /** Opens [huge] with the scan held, does [first] at the top, and lets the scan run. */
    private fun openHeld(first: (Viewer) -> Unit, then: (Viewer) -> Unit) {
        rememberUnfound(huge, 2_900_000)
        val gate = CountDownLatch(1)
        MainActivity.scanGateForTest = gate
        try {
            Viewer.view(huge, keepPlaces = true).use { viewer ->
                assertEquals("the top shows at once", 0, viewer.firstTop())
                assertEquals(0L, viewer.onActivity { it.tableForTest!!.rowCount })
                first(viewer)
                gate.countDown()
                viewer.waitForScan(120_000)
                viewer.waitFor("every row") { it.listForTest.adapter!!.itemCount == 3_000_001 }
                then(viewer)
            }
        } finally {
            gate.countDown()
            MainActivity.scanGateForTest = null
        }
    }

    @Test fun aPlaceTheScanHasToFindIsShownWhenItGetsThere() = openHeld(first = {}) { viewer ->
        viewer.waitFor("the place") { top(it) == 2_900_000 }
        assertTrue(viewer.rowText(2_900_000).startsWith("Row 2900001: "))
    }

    @Test fun aReaderWhoTouchedTheRowsFirstIsNotMoved() = openHeld(
        first = { viewer ->
            viewer.onActivity { activity ->
                val now = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL)) {
                    val event = MotionEvent.obtain(now, now, action, 5f, 5f, 0)
                    activity.dispatchTouchEvent(event)
                    event.recycle()
                }
            }
        },
    ) { viewer -> assertEquals(0, viewer.firstVisible()) }
}
