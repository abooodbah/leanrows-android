package io.github.abooodbah.leanrows

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * CSV files separated by semicolons, tabs or pipes open in columns, as in
 * desktop LeanRows 0.8.0, and the status line names a separator that is not
 * the format's own and says how it was decided. The files come through a
 * content provider in another package, as other apps share them.
 */
@RunWith(AndroidJUnit4::class)
class SeparatorTableTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun Viewer.status() = onActivity { it.statusForTest }

    /** The desktop engine's semicolon file: decimal commas and a quoted semicolon stay in their fields. */
    @Test
    fun aSemicolonCsvOpensInColumnsAndTheStatusSaysSo() = Viewer.view("file/desktop/inline-semicolon.csv").use { viewer ->
        viewer.waitForScan()
        assertEquals(3L, viewer.onActivity { it.tableForTest?.rowCount })
        assertEquals("Row 1: name, price, note", viewer.rowText(0))
        assertEquals("Row 2: apple, 1,50, a;b", viewer.rowText(1))
        assertEquals(listOf("Column 1", "Column 2", "Column 3"), viewer.onActivity { it.stateForTest?.columns?.titles })
        assertTrue(viewer.status(), viewer.status().startsWith("3 rows · CSV · Separator: semicolon (detected)"))
    }

    @Test
    fun aSepLineDecidesAndTheStatusSaysSo() = Viewer.view("file/desktop/inline-sep-line.csv").use { viewer ->
        viewer.waitForScan()
        assertEquals("Row 2: name, city", viewer.rowText(1))
        assertEquals("Row 3: alice, paris,fr", viewer.rowText(2))
        assertTrue(viewer.status(), viewer.status().startsWith("3 rows · CSV · Separator: pipe (from the sep= line)"))
    }

    /** A format's own separator is not named: the comma of a CSV file, the tab of a TSV file. */
    @Test
    fun aFormatsOwnSeparatorIsNotNamed() {
        Viewer.view("file/desktop/weather-stations.csv").use { viewer ->
            viewer.waitForScan()
            assertEquals("1,441 rows · CSV", viewer.status())
        }
        Viewer.view("file/desktop/inline-semicolon.tsv").use { viewer ->
            viewer.waitForScan()
            assertEquals("Row 1: a;b, c", viewer.rowText(0))
            assertEquals("1 row · TSV", viewer.status())
        }
    }

    /** Two hundred thousand rows: the separator comes from the first 64 KiB only. */
    @Test
    fun aLargeSemicolonFileScrollsToItsLastRowAndKeepsItsColumnsWhenRotated() =
        Viewer.view("file/separator/semicolon-200000.csv").use { viewer ->
            viewer.waitForScan(120_000)
            assertEquals(200_001L, viewer.onActivity { it.tableForTest?.rowCount })
            assertEquals("Row 2: 0, Shop 0, Main St, -12,00, EUR", viewer.rowText(1))
            viewer.onActivity { it.listForTest.scrollToPosition(200_000) }
            assertEquals("Row 200001: 199999, Shop 199999, Main St, -12,99, EUR", viewer.rowText(200_000))
            val activity = viewer.onActivity { it }
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
            instrumentation.waitForIdleSync()
            viewer.waitFor("landscape") { it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
            viewer.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            instrumentation.waitForIdleSync()
            viewer.waitFor("portrait") { it.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
            assertTrue("the same activity", viewer.onActivity { it } === activity)
            assertEquals("Row 200001: 199999, Shop 199999, Main St, -12,99, EUR", viewer.rowText(200_000))
            assertEquals(4, viewer.onActivity { it.stateForTest?.columns?.titles?.size })
            assertTrue(viewer.status(), viewer.status().startsWith("200,001 rows · CSV · Separator: semicolon (detected)"))
        }

    /** A quote that never closes: the rest of the file is one field, and the status says so. */
    @Test
    fun anUnterminatedQuoteInASemicolonFileIsReported() = Viewer.view("file/separator/malformed-semicolon.csv").use { viewer ->
        viewer.waitForScan()
        assertEquals(3L, viewer.onActivity { it.tableForTest?.rowCount })
        assertEquals("Row 2: 1, one", viewer.rowText(1))
        val status = viewer.status()
        assertTrue(status, status.startsWith("3 rows · CSV · Separator: semicolon (detected)"))
        assertTrue(status, status.contains("ends inside a quoted field"))
        assertFalse(status, status.contains("Separator: comma"))
    }
}
