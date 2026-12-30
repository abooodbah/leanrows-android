package io.github.abooodbah.leanrows

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.fail

/** Opens files in LeanRows the way other apps do and reads what it shows. */
class Viewer(val scenario: ActivityScenario<MainActivity>) : AutoCloseable {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    fun <T> onActivity(block: (MainActivity) -> T): T {
        var result: T? = null
        scenario.onActivity { result = block(it) }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    fun waitFor(what: String, timeoutMs: Long = 20_000, condition: (MainActivity) -> Boolean) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (onActivity(condition)) return
            SystemClock.sleep(50)
        }
        fail("timed out waiting for $what; status: ${onActivity { it.statusForTest }}; message: ${onActivity { it.messageForTest }}")
    }

    fun waitForScan(timeoutMs: Long = 60_000) =
        waitFor("the scan to finish", timeoutMs) { it.tableForTest?.scanned == true }

    /** The row view bound to [position] once its cells have been read, as "Row N: a, b, c". */
    fun rowText(position: Int, timeoutMs: Long = 20_000): String {
        var text = ""
        waitFor("row ${position + 1} on screen", timeoutMs) { activity ->
            val view = activity.listForTest.findViewHolderForAdapterPosition(position)?.itemView as? RowView
            text = view?.contentDescription?.toString().orEmpty()
            text.contains(':')
        }
        return text
    }

    fun firstVisible(): Int = onActivity {
        (it.listForTest.layoutManager as androidx.recyclerview.widget.LinearLayoutManager).findFirstVisibleItemPosition()
    }

    fun lastVisible(): Int = onActivity {
        (it.listForTest.layoutManager as androidx.recyclerview.widget.LinearLayoutManager).findLastVisibleItemPosition()
    }

    /** A finger drag across the screen, in pixels. */
    fun drag(fromX: Float, fromY: Float, toX: Float, toY: Float, steps: Int = 12) {
        val activity = onActivity { it }
        val start = SystemClock.uptimeMillis()
        Focus.touch(activity, MotionEvent.ACTION_DOWN, start, start, fromX, fromY)
        for (step in 1..steps) {
            val x = fromX + (toX - fromX) * step / steps
            val y = fromY + (toY - fromY) * step / steps
            Focus.touch(activity, MotionEvent.ACTION_MOVE, start, start + step * 16L, x, y)
        }
        Focus.touch(activity, MotionEvent.ACTION_UP, start, start + (steps + 1) * 16L, toX, toY)
    }

    fun tap(x: Float, y: Float) {
        val activity = onActivity { it }
        val start = SystemClock.uptimeMillis()
        Focus.touch(activity, MotionEvent.ACTION_DOWN, start, start, x, y)
        Focus.touch(activity, MotionEvent.ACTION_UP, start, start + 50, x, y)
    }

    override fun close() = scenario.close()

    companion object {
        private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

        /** The app's store of remembered places. */
        val placesFile: File get() = File(context.noBackupFilesDir, MainActivity.PLACES_FILE)

        /**
         * Opens [path] as another app does. Places remembered by an earlier
         * test are forgotten first, unless [keepPlaces].
         */
        fun view(path: String, type: String? = null, keepPlaces: Boolean = false): Viewer {
            if (!keepPlaces) PlaceStore(placesFile).forgetAll()
            val uri = FixtureProvider.uri(path)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, type ?: context.contentResolver.getType(uri))
                .setClass(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            return Viewer(ActivityScenario.launch(intent))
        }

        fun launch(intent: Intent): Viewer {
            PlaceStore(placesFile).forgetAll()
            return Viewer(ActivityScenario.launch(intent.setClass(context, MainActivity::class.java)))
        }

        fun uri(path: String): Uri = FixtureProvider.uri(path)
    }
}
