package io.github.abooodbah.leanrows

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.LocaleList
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.LocaleSpan
import android.util.Log
import android.view.Choreographer
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val numbers: NumberFormat = NumberFormat.getIntegerInstance()

    private lateinit var root: View
    private lateinit var title: TextView
    private lateinit var status: TextView
    private lateinit var tableView: View
    private lateinit var header: HeaderView
    private lateinit var list: RecyclerView
    private lateinit var message: View
    private lateinit var messageText: TextView
    private lateinit var findBar: View
    private lateinit var findText: EditText
    private lateinit var matchCase: CheckBox
    private lateinit var sortCancel: Button
    private lateinit var themeButton: ImageButton
    private lateinit var toolbar: ToolbarLayout
    private lateinit var sheetButton: Button
    private lateinit var saved: SavedSettings
    private var chosenTheme = Theme.SYSTEM
    private var zoom = Zoom.DEFAULT
    private var palette = Palette.LIGHT
    private var settingsSheet: Dialog? = null

    /** What the settings sheet says about the remembered places. */
    private var placesNote = R.string.places_note

    /** The interface text, in the language the app shows. */
    private lateinit var words: Resources
    private var chosenLanguage = LanguageChoice.SYSTEM

    /** The message in the middle of the screen, said again when the language changes. */
    private var messageWords: (() -> String)? = null

    /**
     * The colours the window and the system bars have now. At start they are
     * the XML theme's, which match System in the current light or dark mode,
     * so a start in those colours does not touch the window: changing the
     * bars before the first frame cost about 150 ms on the emulator.
     */
    private var windowPalette: Palette? = null
    private lateinit var layout: LinearLayoutManager
    private lateinit var style: TableStyle
    private lateinit var pan: HorizontalPan

    /** Bumped on every open, so work for an older file never reaches the screen. */
    private val generation = AtomicInteger()
    private var document: Document? = null
    private var drawnReported = false
    private var created = 0L
    private lateinit var places: PlaceStore

    /** An open .xlsx file. Its sheets are shown one at a time, each as CSV. */
    private class Workbook(val book: XlsxBook, val source: DescriptorSource) : AutoCloseable {
        override fun close() {
            book.close()
            source.close()
        }
    }

    /** One open file and the threads working on it. */
    private inner class Document(
        val name: String,
        val table: Table,
        val closeable: AutoCloseable?,
        val state: TableState,
        val generation: Int,
        val workbook: Workbook? = null,
        val sheet: Int = 0,
        /** How the separator of a CSV or TSV file was decided; null for lines and sheets. */
        val separatorOrigin: SeparatorOrigin? = null,
        /** Whether the encoding was chosen in More > Encoding rather than detected. */
        val encodingChosen: Boolean = false,
        /** What recognises the file when it opens again; null for shared text, which is no file. */
        val key: FileKey? = null,
        /** A remembered place that was not found while the file was opened. The top shows until the scan reaches it. */
        var unreached: Place? = null,
    ) {
        /** Set when the reader touched something first: then the rows do not move to the place. */
        var readerMoved = false

        /** The view when all places were forgotten; it is not saved unless the reader moves on. */
        var forgotten: Pair<Int, Int>? = null

        /** Set when another sheet of the same workbook replaces this one. */
        var keepWorkbook = false

        /** Set when the same file is read again with another separator or encoding. */
        var keepSource = false
        val scanThread: ExecutorService = Executors.newSingleThreadExecutor()
        val readThread: ExecutorService = Executors.newSingleThreadExecutor()
        val findThread: ExecutorService = Executors.newSingleThreadExecutor()
        val sortThread: ExecutorService = Executors.newSingleThreadExecutor()
        val finder = Finder(table)
        val findGeneration = AtomicInteger()
        var shownRows = 0L

        /** Set when rows read from a wrong row start were read again. */
        var anchorReplaced = false
        var scanError: IOException? = null
        var lastProgress = 0L

        /** The finished sort the rows are shown in, or null for the file's order. */
        var order: SortedOrder? = null

        /** The sort that is running, if any; [sortGeneration] cancels it. */
        var sorting: SortRequest? = null
        val sortGeneration = AtomicInteger()
        var sortProgress = ""
        /** What the last sort said, said again in the current language each time. */
        var sortNote: (() -> String)? = null

        /** What the last Hide column or Show all columns did, under the status line. */
        var columnNote: (() -> String)? = null

        /** The row (in the file, from 0) of the last Find match. */
        var lastHitRow = -1L

        var windows = rowWindows { first, count -> table.rows(first, count) }
        val adapter = RowsAdapter(this)

        val current: Boolean get() = this@MainActivity.generation.get() == generation && !isDestroyed

        fun rowWindows(read: (Long, Int) -> List<Row>) = RowWindows(
            read,
            readThread,
            post = { main.post(it) },
            loaded = { first, rows -> rowsLoaded(this, first, rows) },
            failed = { error -> readFailed(this, error) },
            ready = { row -> order != null || table.canRead(row) },
        )

        fun close() {
            windows.close()
            sortGeneration.incrementAndGet()
            scanThread.shutdownNow()
            readThread.shutdownNow()
            findThread.shutdownNow()
            sortThread.shutdownNow()
            // Close the file after the threads are done with it.
            val workbook = if (keepWorkbook) null else workbook
            val order = order
            Thread {
                scanThread.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)
                readThread.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)
                findThread.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)
                sortThread.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)
                try {
                    order?.close()
                    if (!keepSource) closeable?.close()
                } catch (ignored: Exception) {
                }
                try {
                    workbook?.close()
                } catch (ignored: Exception) {
                }
            }.start()
        }
    }

    private inner class Holder(val row: RowView) : RecyclerView.ViewHolder(row)

    private inner class RowsAdapter(private val document: Document) : RecyclerView.Adapter<Holder>() {
        override fun getItemCount(): Int = minOf(document.shownRows, Int.MAX_VALUE.toLong()).toInt()

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            rowViewsMade++
            val row = RowView(parent.context, document.state)
            // The height follows the zoom: RowView measures itself.
            row.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            row.setOnClickListener { showCell(row) }
            return Holder(row)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.row.bind(position.toLong(), document.windows.row(position.toLong()))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        created = SystemClock.uptimeMillis()
        setContentView(R.layout.activity_main)
        val inflated = SystemClock.uptimeMillis()
        root = findViewById(R.id.root)
        title = findViewById(R.id.title)
        status = findViewById(R.id.status)
        tableView = findViewById(R.id.table)
        header = findViewById(R.id.header)
        list = findViewById(R.id.rows)
        message = findViewById(R.id.message)
        messageText = findViewById(R.id.message_text)
        findBar = findViewById(R.id.find_bar)
        findText = findViewById(R.id.find_text)
        matchCase = findViewById(R.id.match_case)
        sortCancel = findViewById(R.id.sort_cancel)
        themeButton = findViewById(R.id.theme)
        toolbar = findViewById(R.id.toolbar)
        sheetButton = findViewById(R.id.sheet)
        // On a narrow screen these give way first; the More menu offers them.
        toolbar.giveWay = listOf(R.id.theme, R.id.settings, R.id.sheet, R.id.open, R.id.find).map { findViewById<View>(it) }
        saved = SavedSettings(this)
        places = PlaceStore(File(noBackupFilesDir, PLACES_FILE))
        chosenTheme = saved.theme
        zoom = saved.zoom
        chosenLanguage = saved.language
        words = wordsIn(chosenLanguage.resolve(systemLanguageTag()))
        // The layout was inflated in the table Android picked; relabel it
        // only when the chosen language is another one.
        if (words !== resources) label()
        palette = Palette.of(chosenTheme, systemDark())
        style = TableStyle(this, palette, zoom, columnNames())
        val settingsRead = SystemClock.uptimeMillis()
        applyTheme()
        val themed = SystemClock.uptimeMillis()
        layOutEdgeToEdge()

        layout = LinearLayoutManager(this)
        list.layoutManager = layout
        list.setHasFixedSize(true)
        list.itemAnimator = null
        pan = HorizontalPan(this, { document?.state }, ::panned)
        list.addOnItemTouchListener(pan)
        list.addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
            document?.state?.let { state ->
                state.viewportWidth = right - left
                state.clampOffset()
            }
        }

        findViewById<Button>(R.id.open).setOnClickListener { pickFile() }
        findViewById<Button>(R.id.message_open).setOnClickListener { pickFile() }
        themeButton.setOnClickListener { chooseTheme(chosenTheme.next) }
        findViewById<View>(R.id.settings).setOnClickListener { showSettings() }
        findViewById<Button>(R.id.sheet).setOnClickListener { askForSheet() }
        findViewById<Button>(R.id.find).setOnClickListener { showFindBar() }
        findViewById<Button>(R.id.more).setOnClickListener { showMore(it) }
        sortCancel.setOnClickListener { document?.let { cancelSort(it) } }
        header.contentDescription = say(R.string.header_description)
        header.listener = object : HeaderView.Listener {
            override fun tapped(column: Int) = headerTapped(column)
            override fun longPressed(column: Int) = showColumnMenu(column)
        }
        findViewById<Button>(R.id.find_close).setOnClickListener { hideFindBar() }
        findViewById<Button>(R.id.find_next).setOnClickListener { find(forward = true) }
        findViewById<Button>(R.id.find_previous).setOnClickListener { find(forward = false) }
        findText.setOnEditorActionListener { _, action, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (action == EditorInfo.IME_ACTION_SEARCH || enter) {
                find(forward = true)
                true
            } else {
                false
            }
        }

        Sources.clean(cacheDir)
        if (!openFrom(intent)) showMessage({ say(R.string.empty) }, showOpen = true)
        // scripts/measure.sh prints this line: where the start spends its time.
        val steps = "process start to create ${created - android.os.Process.getStartUptimeMillis()} ms, layout ${inflated - created} ms, " +
            "settings ${settingsRead - inflated} ms, theme ${themed - settingsRead} ms, rest ${SystemClock.uptimeMillis() - themed} ms"
        var firstDraw = true
        window.decorView.viewTreeObserver.addOnDrawListener {
            if (firstDraw) {
                firstDraw = false
                Log.i(TAG, "create steps: $steps, first draw ${SystemClock.uptimeMillis() - created} ms after create")
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openFrom(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The system switched light and dark: recolour in place, keeping the
        // open file and the place in it.
        if (chosenTheme == Theme.SYSTEM && Palette.of(chosenTheme, systemDark()) != palette) applyTheme()
    }

    /** Any touch or key: a place that is still being looked for no longer moves the rows. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        document?.readerMoved = true
    }

    override fun onPause() {
        super.onPause()
        document?.let { savePlace(it) }
    }

    override fun onStop() {
        super.onStop()
        // From here on Android may end the app without another word.
        places.finishWrites()
    }

    override fun onDestroy() {
        generation.incrementAndGet()
        document?.close()
        document = null
        super.onDestroy()
    }

    @Deprecated("Activity result API from the platform; AndroidX is not used.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == REQUEST_OPEN && resultCode == RESULT_OK && uri != null) open(uri, data.type)
    }

    // Opening

    /** Returns false when the intent carries nothing to open. */
    private fun openFrom(intent: Intent?): Boolean {
        when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data?.let {
                open(it, intent.type)
                return true
            }
            Intent.ACTION_SEND -> {
                val stream = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (stream != null) {
                    open(stream, intent.type)
                    return true
                }
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let { text ->
                    openText(text, intent.type)
                    return true
                }
            }
        }
        return false
    }

    private fun open(uri: Uri, type: String?) {
        // A file:// URI would be read with this app's own access, not a grant.
        if (uri.scheme != "content") {
            showMessage({ say(R.string.open_not_shared) }, showOpen = true)
            return
        }
        val opening = begin()
        toolbar.showTitle(uri.lastPathSegment ?: say(R.string.app_name))
        status.text = say(R.string.status_opening)
        val cacheDir = cacheDir
        Thread {
            val result = try {
                Sources.open(contentResolver, uri, cacheDir, { generation.get() != opening }) { copied ->
                    main.post {
                        if (generation.get() == opening) status.text = say(R.string.status_copying, megabytes(copied))
                    }
                }
            } catch (error: Exception) {
                main.post { if (generation.get() == opening) openFailed(error) }
                return@Thread
            }
            val head = ByteArray(minOf(result.source.size, FileKey.HEAD_BYTES.toLong()).toInt())
            try {
                readFully(result.source, head)
            } catch (error: IOException) {
                result.source.close()
                main.post { if (generation.get() == opening) openFailed(error) }
                return@Thread
            }
            val sample = if (head.size > SAMPLE_BYTES) head.copyOf(SAMPLE_BYTES) else head
            val mimeType = type ?: contentResolver.getType(uri)
            if (XlsxBook.recognises(result.name, mimeType, sample)) {
                val workbook = try {
                    Workbook(XlsxBook.open(result.source), result.source)
                } catch (error: Exception) {
                    result.source.close()
                    main.post { if (generation.get() == opening) openFailed(error) }
                    return@Thread
                }
                val sheets = workbook.book.sheets.size
                val place = findPlace(workbook.book.key)?.takeIf { it.sheet in 1..sheets }
                showSheet(result.name, workbook, place?.let { it.sheet.toInt() - 1 } ?: 0, opening, place)
                return@Thread
            }
            val reading = try {
                decide(result.name, mimeType, sample, result.source)
            } catch (error: IOException) {
                result.source.close()
                main.post { if (generation.get() == opening) openFailed(error) }
                return@Thread
            }
            val key = FileKey.text(head)
            val place = findPlace(key)?.takeIf { it.sheet == 0L }
            val table = Table(result.source, reading.format)
            val first = firstRows(table, place)
            main.post {
                if (generation.get() == opening) {
                    show(result.name, table, result.source, opening, separatorOrigin = reading.origin, key = key, place = place, first = first)
                } else {
                    result.source.close()
                }
            }
        }.start()
    }

    /** The place remembered for a file. Runs on a worker thread. */
    private fun findPlace(key: FileKey): Place? {
        val started = SystemClock.elapsedRealtimeNanos()
        val place = places.find(key)
        // scripts/measure.sh reads this line.
        Log.i(TAG, "place ${if (place == null) "not found" else "found"} in ${(SystemClock.elapsedRealtimeNanos() - started) / 1000} us")
        return place
    }

    /**
     * Reads what the first screen shows: the rows at [place], or the top
     * without one or when it is not found at once. Runs on a worker thread.
     */
    private fun firstRows(table: Table, place: Place?): FirstRows? = try {
        place?.let { table.rowsAt(it) } ?: table.firstRows()
    } catch (error: IOException) {
        // The scan meets the same error and says so.
        null
    }

    /**
     * Writes sheet [index] of [workbook] as CSV into the cache and shows it,
     * at [place] when there is one. Runs on a worker thread. The CSV is
     * unlinked once it is open.
     */
    private fun showSheet(name: String, workbook: Workbook, index: Int, opening: Int, place: Place? = null) {
        val sheet = workbook.book.sheets[index]
        main.post { if (generation.get() == opening) status.text = say(R.string.status_reading_sheet, sheet.name) }
        val folder = File(cacheDir, "sheets").apply { mkdirs() }
        val cancelled = { generation.get() != opening }
        val source = try {
            val file = File.createTempFile("sheet", ".csv", folder)
            try {
                val started = SystemClock.uptimeMillis()
                val written = FileOutputStream(file).use { output ->
                    workbook.book.writeCsv(index, SpaceCheck(output, folder), cancelled) { rows ->
                        main.post {
                            if (generation.get() == opening) status.text = say(R.string.status_reading_sheet_rows, sheet.name, numbers.format(rows))
                        }
                    }
                }
                // scripts/measure.sh reads this line.
                Log.i(TAG, "wrote sheet ${index + 1} as $written CSV rows in ${SystemClock.uptimeMillis() - started} ms")
                val copy = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                DescriptorSource(copy, copy.statSize)
            } finally {
                file.delete()
            }
        } catch (error: Exception) {
            main.post {
                if (generation.get() == opening) {
                    openFailed(error)
                    workbook.close()
                } else if (document?.workbook !== workbook) {
                    workbook.close()
                }
            }
            return
        }
        val table = Table(source, Format.CSV)
        val first = firstRows(table, place)
        main.post {
            if (generation.get() == opening) {
                show(name, table, source, opening, workbook, index, key = workbook.book.key, place = place, first = first)
            } else {
                source.close()
                if (document?.workbook !== workbook) workbook.close()
            }
        }
    }

    /** Stops writing a sheet before the device runs out of space. */
    private class SpaceCheck(output: FileOutputStream, private val folder: File) : FilterOutputStream(output) {
        private var written = 0L

        override fun write(b: Int) {
            out.write(b)
            counted(1)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            counted(len)
        }

        private fun counted(bytes: Int) {
            written += bytes
            if (written % (8L * 1024 * 1024) < bytes && folder.usableSpace < Sources.RESERVE_BYTES) throw NotEnoughSpace()
        }
    }

    private fun askForSheet() {
        val document = document ?: return
        val workbook = document.workbook ?: return
        val names = workbook.book.sheets.map { it.name }.toTypedArray()
        dialogForTest = AlertDialog.Builder(dialogContext())
            .setTitle(say(R.string.sheet))
            .setItems(names) { _, which -> if (which != document.sheet) switchSheet(document, which) }
            .setNegativeButton(say(R.string.close), null)
            .show()
    }

    private fun switchSheet(current: Document, index: Int) {
        val workbook = current.workbook ?: return
        if (this.document !== current) return
        current.keepWorkbook = true
        val opening = begin()
        Thread { showSheet(current.name, workbook, index, opening) }.start()
    }

    private fun openText(text: String, type: String?) {
        val opening = begin()
        val bytes = text.toByteArray(Charsets.UTF_8)
        val source = ByteArraySource(bytes)
        val reading = decide(null, type, bytes.copyOf(minOf(bytes.size, 4096)), source)
        show(say(R.string.shared_text), Table(source, reading.format), null, opening, separatorOrigin = reading.origin)
    }

    /**
     * The format of a text file, with the separator of a CSV file chosen from
     * its first 64 KiB as the desktop chooses it.
     */
    private fun decide(name: String?, mimeType: String?, head: ByteArray, source: ByteSource): Reading {
        val started = SystemClock.elapsedRealtimeNanos()
        val reading = Format.decide(name, mimeType, head) { Sample.of(source) }
        // scripts/measure.sh reads this line.
        Log.i(TAG, "format ${reading.format.kind} with ${reading.format.separator} (${reading.origin}) in ${reading.format.encoding} in ${(SystemClock.elapsedRealtimeNanos() - started) / 1000} us")
        return reading
    }

    /** Stops work on the current file and returns the new generation. */
    private fun begin(): Int {
        document?.let { savePlace(it) }
        val opening = generation.incrementAndGet()
        document?.close()
        document = null
        list.adapter = null
        // The start screen's text is not the answer for this file.
        message.visibility = View.GONE
        toolbar.want(sheetButton, false)
        sortCancel.visibility = View.GONE
        hideFindBar()
        return opening
    }

    private fun show(
        name: String,
        table: Table,
        closeable: AutoCloseable?,
        opening: Int,
        workbook: Workbook? = null,
        sheet: Int = 0,
        separatorOrigin: SeparatorOrigin? = null,
        encodingChosen: Boolean = false,
        key: FileKey? = null,
        /** Where the reader stopped, and the rows read for the first screen: those at the place when it was found. */
        place: Place? = null,
        first: FirstRows? = null,
    ) {
        val state = TableState(style, style.columns(table.format.delimiter == null, lettered = workbook != null))
        state.viewportWidth = list.width
        val unreached = place?.takeIf { it.row > 0 && (first == null || first.row == 0L) }
        val document = Document(name, table, closeable, state, opening, workbook, sheet, separatorOrigin, encodingChosen, key, unreached)
        toolbar.want(sheetButton, workbook != null && workbook.book.sheets.size > 1)
        this.document = document
        toolbar.showTitle(name)
        header.state = state
        list.adapter = document.adapter
        if (first != null) showFirst(document, first)
        message.visibility = View.GONE
        tableView.visibility = View.VISIBLE
        // Only now is a frame with the rows on its way.
        if (first != null) reportDrawn()
        updateStatus(document)
        document.scanThread.execute {
            try {
                scanGateForTest?.await()
                val started = SystemClock.uptimeMillis()
                val finished = table.scan(cancelled = { !document.current }) { rows ->
                    scanProgress(document, rows, done = false)
                }
                // scripts/measure.sh reads this line.
                if (finished) Log.i(TAG, "indexed ${table.rowCount} rows in ${SystemClock.uptimeMillis() - started} ms")
                scanProgress(document, table.rowCount, done = true)
            } catch (error: IOException) {
                main.post {
                    document.scanError = error
                    if (document.current) updateStatus(document)
                }
            }
        }
    }

    /** Puts the rows read while the file was opened on the first screen. */
    private fun showFirst(document: Document, first: FirstRows) {
        document.windows.put(first.first, first.rows)
        document.shownRows = first.first + first.rows.size
        val columns = document.state.columns
        columns.fit(first.rows)
        columns.fitRowNumbers(document.shownRows)
        if (first.row > 0 || first.column > 0) scrollToPlace(document, first.row, first.column)
    }

    /** Puts [row] at the top and [column] at the left, without marking the row. */
    private fun scrollToPlace(document: Document, row: Long, column: Int) {
        val columns = document.state.columns
        document.state.offsetX = columns.left(column.coerceIn(0, maxOf(0, columns.titles.size - 1)))
        // Before the first layout the width is not known; the layout clamps it then.
        if (document.state.viewportWidth > 0) document.state.clampOffset()
        layout.scrollToPositionWithOffset(row.toInt(), 0)
    }

    /**
     * Remembers the top row and the first column in view. A sorted view's
     * rows are not the file's, so it is not saved, and neither is a top that
     * only waits for the place.
     */
    private fun savePlace(document: Document) {
        val key = document.key ?: return
        if (document.order != null) return
        val view = viewOf(document)
        val (row, column) = view
        if (row < 0) return
        if (row == 0 && column == 0 && document.unreached != null) return
        if (document.forgotten == view) return
        document.forgotten = null
        val sheet = if (document.workbook == null) 0L else document.sheet + 1L
        places.save(key, document.table.withAnchor(Place(sheet, row.toLong(), column.toLong())))
    }

    /** The top row, or -1 before the first layout, and the first column in view, as the file numbers them. */
    private fun viewOf(document: Document): Pair<Int, Int> {
        val state = document.state
        val column = if (state.offsetX <= 0f) 0 else state.columns.columnAt(state.offsetX).coerceAtLeast(0)
        return layout.findFirstVisibleItemPosition() to column
    }

    /** Forgets every place, the open file's too until the reader moves on in it. */
    private fun forgetPlaces(): Boolean {
        document?.let { document ->
            document.unreached = null
            document.forgotten = viewOf(document)
        }
        return places.forgetAll()
    }

    /**
     * After a step of the scan: moves to the place it has now reached, unless
     * the reader moved first, and reads the rows that waited for it.
     */
    private fun followScan(document: Document, rows: Long, done: Boolean) {
        if (document.table.anchorWasWrong && !document.anchorReplaced && document.order == null) {
            // The rows shown carry the numbers of another version of the file.
            document.anchorReplaced = true
            document.windows.close()
            document.windows = document.rowWindows { first, count -> document.table.rows(first, count) }
            document.shownRows = rows
            @Suppress("NotifyDataSetChanged") // Every row may be another one.
            document.adapter.notifyDataSetChanged()
        }
        val place = document.unreached
        if (place != null && (rows > place.row || done)) {
            document.unreached = null
            // A screen reader scrolls without a touch.
            val atTop = layout.findFirstVisibleItemPosition() <= 0 && document.state.offsetX == 0f
            if (atTop && !document.readerMoved && document.order == null && rows > 0) {
                scrollToPlace(document, minOf(place.row, rows - 1), place.column.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                panned()
            }
        }
        if (document.windows.waiting) {
            document.windows.waiting = false
            val top = layout.findFirstVisibleItemPosition()
            if (top >= 0) document.adapter.notifyItemRangeChanged(top, layout.findLastVisibleItemPosition() - top + 1)
        }
    }

    private fun scanProgress(document: Document, rows: Long, done: Boolean) {
        // About ten screen updates a second while indexing.
        val now = SystemClock.uptimeMillis()
        if (!done && now - document.lastProgress < 100) return
        document.lastProgress = now
        main.post {
            if (!document.current) return@post
            val before = document.shownRows
            val after = maxOf(rows, before)
            if (after > before && document.order == null) {
                document.shownRows = after
                document.adapter.notifyItemRangeInserted(before.toInt(), (after - before).toInt())
            }
            followScan(document, rows, done)
            if (document.state.columns.fitRowNumbers(after)) relayout(document)
            updateStatus(document)
        }
    }

    private fun rowsLoaded(document: Document, first: Long, rows: List<Row>) {
        if (!document.current) return
        val count = rows.size
        if (first + count > document.shownRows) {
            // Rows can be read before the scan has counted them.
            val before = document.shownRows
            document.shownRows = first + count
            document.adapter.notifyItemRangeInserted(before.toInt(), (document.shownRows - before).toInt())
        }
        // The first rows read decide the column widths.
        if (document.state.columns.fit(rows)) {
            relayout(document)
        } else {
            document.adapter.notifyItemRangeChanged(first.toInt(), count)
        }
        reportDrawn()
    }

    /** Reports the first rows, once the frame that shows them is drawn. */
    private fun reportDrawn(framesLeft: Int = 10) {
        if (drawnReported) return
        drawnReported = true
        list.post {
            // Without a row laid out no frame has shown one yet.
            if (list.childCount == 0) {
                drawnReported = false
                if (framesLeft > 0) list.postOnAnimation { reportDrawn(framesLeft - 1) }
                return@post
            }
            reportFullyDrawn()
            // scripts/measure.sh reads this line, also after the activity is recreated.
            Log.i(TAG, "rows drawn ${SystemClock.uptimeMillis() - created} ms after create")
        }
    }

    private fun relayout(document: Document) {
        document.state.clampOffset()
        header.requestLayout()
        header.invalidate()
        document.adapter.notifyItemRangeChanged(0, document.adapter.itemCount)
    }

    private fun readFailed(document: Document, error: IOException) {
        if (!document.current) return
        Log.w(TAG, "read failed", error)
        status.text = say(R.string.read_rows_failed, error.message.orEmpty())
    }

    private fun openFailed(error: Exception) {
        Log.w(TAG, "open failed", error)
        val text = when (error) {
            is NotEnoughSpace -> { -> say(R.string.open_no_space) }
            is FileNotFoundException, is SecurityException -> { -> say(R.string.open_not_allowed) }
            is XlsxException -> { -> error.message.orEmpty() }
            else -> { -> say(R.string.open_failed, error.message.orEmpty()) }
        }
        toolbar.showTitle(say(R.string.app_name))
        status.text = ""
        showMessage(text, showOpen = true)
    }

    private fun showMessage(text: () -> String, showOpen: Boolean) {
        tableView.visibility = View.GONE
        message.visibility = View.VISIBLE
        messageWords = text
        messageText.text = text()
        findViewById<View>(R.id.message_open).visibility = if (showOpen) View.VISIBLE else View.GONE
        if (!drawnReported) {
            drawnReported = true
            message.post { reportFullyDrawn() }
        }
    }

    private fun updateStatus(document: Document) {
        val table = document.table
        val parts = mutableListOf<String>()
        // Rows shown at a place the scan has not reached are not counted yet.
        val rows = if (document.order != null || table.hasAnchor) table.rowCount else maxOf(table.rowCount, document.shownRows)
        parts += when {
            table.scanned -> if (rows == 1L) say(R.string.status_one_row) else say(R.string.status_rows, numbers.format(rows))
            else -> say(R.string.status_indexing, numbers.format(rows))
        }
        val workbook = document.workbook
        val kind = if (workbook != null) say(R.string.status_sheet, workbook.book.sheets[document.sheet].name) else when (table.format.kind) {
            Format.Kind.CSV -> say(R.string.format_csv)
            Format.Kind.TSV -> say(R.string.format_tsv)
            Format.Kind.JSONL -> say(R.string.format_jsonl)
            Format.Kind.LOG -> say(R.string.format_text)
        }
        parts += kind
        separatorNote(table.format, document.separatorOrigin)?.let { parts += it }
        // The encoding is named when it is not UTF-8, after the separator, as on the desktop.
        if (table.format.encoding != TextEncoding.UTF8) {
            parts += say(if (document.encodingChosen) R.string.status_encoding_chosen else R.string.status_encoding_detected, table.format.encoding.label)
        }
        document.order?.let { parts += say(R.string.status_sorted_by, describe(document, it.request)) }
        when (val hidden = document.state.columns.hiddenCount) {
            0 -> Unit
            1 -> parts += say(R.string.status_one_hidden)
            else -> parts += say(R.string.status_many_hidden, numbers.format(hidden))
        }
        var text = parts.joinToString(" · ")
        if (table.scanned && rows == 0L) text = say(R.string.status_empty_file) + " · " + kind
        if (document.sorting != null) text = document.sortProgress
        document.sortNote?.let { text += "\n" + it() }
        document.columnNote?.let { text += "\n" + it() }
        if (table.unterminatedQuote) text += "\n" + say(R.string.status_unterminated_quote)
        document.scanError?.let { text += "\n" + say(R.string.status_reading_stopped, it.message.orEmpty()) }
        status.text = text
    }

    /**
     * Names a separator that is not the format's own, and how it was
     * decided, as the desktop's status bar does. The comma of a CSV file and
     * the tab of a TSV file are not named.
     */
    private fun separatorNote(format: Format, origin: SeparatorOrigin?): String? {
        val separator = format.separator ?: return null
        if (separator == format.kind.separator) return null
        val name = say(
            when (separator) {
                Separator.COMMA -> R.string.separator_comma
                Separator.SEMICOLON -> R.string.separator_semicolon
                Separator.TAB -> R.string.separator_tab
                Separator.PIPE -> R.string.separator_pipe
            },
        )
        return when (origin) {
            SeparatorOrigin.SAMPLE -> say(R.string.status_separator_detected, name)
            SeparatorOrigin.SEP_LINE -> say(R.string.status_separator_line, name)
            SeparatorOrigin.CHOSEN -> say(R.string.status_separator_chosen, name)
            SeparatorOrigin.KIND, null -> null
        }
    }

    private fun pickFile() {
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, PICKER_TYPES)
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(pick, REQUEST_OPEN)
        } catch (error: ActivityNotFoundException) {
            status.text = say(R.string.no_file_picker)
        }
    }

    // Moving around

    private fun panned() {
        header.invalidate()
        for (index in 0 until list.childCount) list.getChildAt(index).invalidate()
    }

    private fun scrollTo(row: Long) {
        val document = document ?: return
        document.state.highlightedRow = row
        layout.scrollToPositionWithOffset(row.toInt(), style.rowHeight * 2)
        document.adapter.notifyItemRangeChanged(0, document.adapter.itemCount)
    }

    private fun askForRow() {
        val document = document ?: return
        val rows = maxOf(document.table.rowCount, document.shownRows)
        if (rows == 0L) return
        val field = EditText(dialogContext()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = say(R.string.go_to_row_hint, numbers.format(rows))
            setSingleLine()
        }
        val dialog = AlertDialog.Builder(dialogContext())
            .setTitle(say(R.string.go_to_row))
            .setView(field)
            .setPositiveButton(say(R.string.go), null)
            .setNegativeButton(say(R.string.close), null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val number = field.text.toString().toLongOrNull()
                val available = maxOf(document.table.rowCount, document.shownRows)
                if (number == null || number < 1 || number > available) {
                    field.error = if (document.table.scanned) {
                        say(R.string.go_to_row_range, numbers.format(available))
                    } else {
                        say(R.string.go_to_row_indexed, numbers.format(available))
                    }
                } else {
                    dialog.dismiss()
                    goTo(number - 1)
                }
            }
        }
        dialog.show()
        dialogForTest = dialog
        field.requestFocus()
    }

    /** Shows row [row] (from 0) of the file, wherever the sort has put it. */
    private fun goTo(row: Long) {
        val document = document ?: return
        val position = try {
            document.order?.rankOf(row) ?: row
        } catch (error: IOException) {
            status.text = say(R.string.sorted_order_failed, error.message.orEmpty())
            return
        }
        scrollTo(position)
    }

    private fun showCell(row: RowView) {
        val (column, text) = row.cellAtLastTouch() ?: return
        val document = document ?: return
        val name = document.state.columns.titles.getOrElse(column) { say(R.string.data_column, column + 1) }
        val body = TextView(dialogContext()).apply {
            this.text = text.ifEmpty { say(R.string.cell_empty) }
            setTextIsSelectable(true)
            setTextColor(palette.textPrimary)
            textSize = 15f
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding / 2, padding, 0)
        }
        dialogForTest = AlertDialog.Builder(dialogContext())
            .setTitle(say(R.string.cell_title, row.number.toLongOrNull()?.let { numbers.format(it) } ?: row.number, name))
            .setView(body)
            .setPositiveButton(say(R.string.copy)) { _, _ ->
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText(say(R.string.clip_cell, name, row.number), text))
            }
            .setNeutralButton(say(R.string.copy_row)) { _, _ ->
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText(say(R.string.accessible_row, row.number), row.copyText()))
            }
            .setNegativeButton(say(R.string.close), null)
            .show()
    }

    // Find

    private fun showFindBar() {
        if (document == null) return
        findBar.visibility = View.VISIBLE
        findText.requestFocus()
        getSystemService(InputMethodManager::class.java).showSoftInput(findText, 0)
    }

    private fun hideFindBar() {
        if (findBar.visibility != View.VISIBLE) return
        findBar.visibility = View.GONE
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(findText.windowToken, 0)
        document?.let {
            it.findGeneration.incrementAndGet()
            it.lastHitRow = -1
            if (it.state.highlightedRow >= 0) {
                it.state.highlightedRow = -1
                it.adapter.notifyItemRangeChanged(0, it.adapter.itemCount)
            }
        }
    }

    private fun find(forward: Boolean) {
        val document = document ?: return
        val text = findText.text.toString()
        if (text.isEmpty()) {
            status.text = say(R.string.find_empty)
            return
        }
        // Find writes the text in the file's encoding, and says so when it cannot, as on the desktop.
        document.table.format.encoding.unwritable(text)?.let { character ->
            document.findGeneration.incrementAndGet()
            status.text = say(R.string.find_not_encodable, String(Character.toChars(character)), document.table.format.encoding.label)
            return
        }
        val exact = matchCase.isChecked
        val order = document.order
        // In a sorted view Find still moves through the file's own order.
        val from = if (order != null) {
            if (document.lastHitRow >= 0) document.lastHitRow else if (forward) -1 else Long.MAX_VALUE
        } else if (document.state.highlightedRow >= 0) {
            document.state.highlightedRow
        } else if (forward) {
            layout.findFirstVisibleItemPosition().toLong() - 1
        } else {
            layout.findFirstVisibleItemPosition().toLong().coerceAtLeast(0)
        }
        val search = document.findGeneration.incrementAndGet()
        document.columnNote = null
        status.text = say(R.string.find_searching, text)
        val started = SystemClock.uptimeMillis()
        document.findThread.execute {
            val stale = { !document.current || document.findGeneration.get() != search || document.order !== order }
            var position = -1L
            val hit = try {
                if (forward) {
                    document.finder.next(text, exact, from, stale)
                } else {
                    document.finder.previous(text, exact, from, stale)
                }.also { hit -> if (hit != null) position = order?.rankOf(hit.row) ?: hit.row }
            } catch (error: IOException) {
                main.post { if (!stale()) status.text = say(R.string.find_stopped, error.message.orEmpty()) }
                return@execute
            }
            // scripts/measure.sh reads this line.
            Log.i(TAG, "find ${if (forward) "next" else "previous"} ${hit?.row ?: "none"} in ${SystemClock.uptimeMillis() - started} ms")
            main.post {
                if (stale()) return@post
                // Find reads whole rows, hidden columns included, as on the desktop.
                val hidden = document.state.columns.hiddenCount > 0
                if (hit == null) {
                    updateStatus(document)
                    status.text = say(R.string.find_none, text) + (if (exact) say(R.string.find_none_case) else "") +
                        if (hidden) say(R.string.find_none_hidden) else ""
                } else {
                    document.lastHitRow = hit.row
                    scrollTo(position)
                    val wrapped = when {
                        !hit.wrapped -> ""
                        forward -> say(R.string.find_from_top)
                        else -> say(R.string.find_from_bottom)
                    }
                    status.text = say(R.string.find_match, text, numbers.format(hit.row + 1)) + wrapped +
                        if (hidden) say(R.string.find_match_hidden) else ""
                }
            }
        }
    }

    // Sorting

    private fun headerTapped(column: Int) {
        val document = document ?: return
        if (column == HeaderView.ROW) {
            restoreOrder(document)
            return
        }
        val current = document.sorting ?: document.order?.request
        val next = if (current != null && current.column == column) {
            current.copy(descending = !current.descending)
        } else {
            SortRequest(column, SortMode.TEXT, descending = false)
        }
        sort(document, next)
    }

    /**
     * The long-press menu of a column title: the sort orders, as since 0.2.0,
     * then Hide column and Show all columns, as on the desktop's header menu.
     */
    private fun showColumnMenu(column: Int) {
        val document = document ?: return
        val popup = PopupMenu(menuContext(), header)
        if (column >= 0) addSortItems(popup)
        popup.menu.add(0, R.id.restore_order, 0, say(R.string.restore_order)).isEnabled = document.order != null
        val columns = document.state.columns
        if (column >= 0) popup.menu.add(0, R.id.hide_column, 0, say(R.string.hide_column)).isEnabled = columns.canHide(column)
        popup.menu.add(0, R.id.show_all_columns, 0, say(R.string.show_all_columns)).isEnabled = columns.hiddenCount > 0
        showPopup(popup, document, column)
    }

    private fun showMore(anchor: View) {
        val document = document
        val popup = PopupMenu(menuContext(), anchor)
        // Toolbar buttons that gave way on a narrow screen come first. The
        // theme button needs no item: the settings sheet has the same choice.
        for (button in toolbar.gaveWay) {
            val label = when (button.id) {
                R.id.sheet -> R.string.sheet
                R.id.find -> R.string.find
                R.id.open -> R.string.open
                R.id.settings -> R.string.settings
                else -> continue
            }
            popup.menu.add(0, button.id, 0, say(label))
        }
        if (document != null) {
            popup.menu.add(0, R.id.go_to, 0, say(R.string.go_to_row))
            popup.menu.add(0, R.id.sort_by, 0, say(R.string.sort_by))
            val column = (document.sorting ?: document.order?.request)?.column
            if (column != null) addSortItems(popup)
            popup.menu.add(0, R.id.restore_order, 0, say(R.string.restore_order)).isEnabled = document.order != null
            popup.menu.add(0, R.id.cancel_sort, 0, say(R.string.cancel_sort)).isEnabled = document.sorting != null
            val columns = document.state.columns
            popup.menu.add(0, R.id.hide_column, 0, say(R.string.hide_column_choose)).isEnabled = columns.shown.any(columns::canHide)
            popup.menu.add(0, R.id.show_all_columns, 0, say(R.string.show_all_columns)).isEnabled = columns.hiddenCount > 0
            // Greyed for text lines and Excel sheets, as on the desktop.
            popup.menu.add(0, R.id.choose_separator, 0, say(R.string.separator)).isEnabled =
                document.workbook == null && document.table.format.separator != null
            // Greyed for Excel sheets, which are not text files.
            popup.menu.add(0, R.id.choose_encoding, 0, say(R.string.encoding)).isEnabled = document.workbook == null
        }
        showPopup(popup, document, column = -1)
    }

    private fun addSortItems(popup: PopupMenu) {
        for (id in listOf(R.id.sort_text_ascending, R.id.sort_text_descending, R.id.sort_numbers_ascending, R.id.sort_numbers_descending)) {
            popup.menu.add(0, id, 0, sortItemTitle(id))
        }
    }

    private fun sortItemTitle(id: Int) = say(
        when (id) {
            R.id.sort_text_ascending -> R.string.sort_text_ascending
            R.id.sort_text_descending -> R.string.sort_text_descending
            R.id.sort_numbers_ascending -> R.string.sort_numbers_ascending
            else -> R.string.sort_numbers_descending
        },
    )

    private fun showPopup(popup: PopupMenu, document: Document?, column: Int) {
        popup.setOnMenuItemClickListener { item ->
            val target = if (column >= 0) column else (document?.sorting ?: document?.order?.request)?.column ?: 0
            when (item.itemId) {
                R.id.sheet -> askForSheet()
                R.id.find -> showFindBar()
                R.id.open -> pickFile()
                R.id.settings -> showSettings()
            }
            if (document != null) {
                when (item.itemId) {
                    R.id.go_to -> askForRow()
                    R.id.sort_by -> askForSortColumn(document)
                    R.id.sort_text_ascending -> sort(document, SortRequest(target, SortMode.TEXT, false))
                    R.id.sort_text_descending -> sort(document, SortRequest(target, SortMode.TEXT, true))
                    R.id.sort_numbers_ascending -> sort(document, SortRequest(target, SortMode.NUMERIC, false))
                    R.id.sort_numbers_descending -> sort(document, SortRequest(target, SortMode.NUMERIC, true))
                    R.id.restore_order -> restoreOrder(document)
                    R.id.cancel_sort -> cancelSort(document)
                    R.id.hide_column -> if (column >= 0) hideColumn(document, column) else askForColumnToHide(document)
                    R.id.show_all_columns -> showAllColumns(document)
                    R.id.choose_separator -> askForSeparator(document)
                    R.id.choose_encoding -> askForEncoding(document)
                }
            }
            true
        }
        popup.setOnDismissListener { if (popupForTest === popup) popupForTest = null }
        popup.show()
        popupForTest = popup
    }

    private fun askForSeparator(document: Document) {
        val current = document.table.format.separator ?: return
        val labels = Separator.entries.map {
            say(
                when (it) {
                    Separator.COMMA -> R.string.separator_menu_comma
                    Separator.SEMICOLON -> R.string.separator_menu_semicolon
                    Separator.TAB -> R.string.separator_menu_tab
                    Separator.PIPE -> R.string.separator_menu_pipe
                },
            )
        }.toTypedArray()
        dialogForTest = AlertDialog.Builder(dialogContext())
            .setTitle(say(R.string.separator))
            .setSingleChoiceItems(labels, current.ordinal) { dialog, which ->
                dialog.dismiss()
                chooseSeparator(document, Separator.entries[which])
            }
            .setNegativeButton(say(R.string.close), null)
            .show()
    }

    /**
     * Reads the open file again with [separator], as the desktop reopens it
     * in the same tab. The file is not changed. Choosing the separator in
     * use does nothing.
     */
    private fun chooseSeparator(current: Document, separator: Separator) {
        if (this.document !== current || current.workbook != null) return
        val format = current.table.format
        if (format.separator == null || format.separator == separator) return
        current.keepSource = true
        val opening = begin()
        show(
            current.name,
            Table(current.table.source, format.withSeparator(separator)),
            current.closeable,
            opening,
            separatorOrigin = SeparatorOrigin.CHOSEN,
            encodingChosen = current.encodingChosen,
            key = current.key,
        )
    }

    private fun askForEncoding(document: Document) {
        val current = document.table.format.encoding
        val labels = TextEncoding.entries.map {
            say(
                when (it) {
                    TextEncoding.UTF8 -> R.string.encoding_menu_utf8
                    TextEncoding.WINDOWS_1252 -> R.string.encoding_menu_windows_1252
                },
            )
        }.toTypedArray()
        dialogForTest = AlertDialog.Builder(dialogContext())
            .setTitle(say(R.string.encoding))
            .setSingleChoiceItems(labels, current.ordinal) { dialog, which ->
                dialog.dismiss()
                chooseEncoding(document, TextEncoding.entries[which])
            }
            .setNegativeButton(say(R.string.close), null)
            .show()
    }

    /**
     * Reads the open file again in [encoding], as the desktop reopens it in
     * the same tab. The file is not changed, and the separator stays.
     * Choosing the encoding in use does nothing.
     */
    private fun chooseEncoding(current: Document, encoding: TextEncoding) {
        if (this.document !== current || current.workbook != null) return
        val format = current.table.format
        if (format.encoding == encoding) return
        current.keepSource = true
        val opening = begin()
        show(
            current.name,
            Table(current.table.source, format.withEncoding(encoding)),
            current.closeable,
            opening,
            separatorOrigin = current.separatorOrigin,
            encodingChosen = true,
            key = current.key,
        )
    }

    private fun askForSortColumn(document: Document) {
        val titles = document.state.columns.titles.toTypedArray()
        dialogForTest = AlertDialog.Builder(dialogContext())
            .setTitle(say(R.string.sort_by))
            .setItems(titles) { _, which -> headerTapped(which) }
            .setNegativeButton(say(R.string.close), null)
            .show()
    }

    /** "Column 3, text, ascending", or "Column 3 (hidden), text, ascending". */
    private fun describe(document: Document, request: SortRequest): String {
        val title = document.state.columns.titles.getOrElse(request.column) { say(R.string.data_column, request.column + 1) }
        val marker = if (document.state.columns.isHidden(request.column)) say(R.string.sort_hidden_marker) else ""
        val mode = say(if (request.mode == SortMode.TEXT) R.string.sort_mode_text else R.string.sort_mode_numbers)
        return say(R.string.sort_description, title, marker, mode, say(if (request.descending) R.string.sort_descending else R.string.sort_ascending))
    }

    // Hiding columns

    /** More > Hide column…: a list of the shown columns. */
    private fun askForColumnToHide(document: Document) {
        val columns = document.state.columns
        val shown = columns.shown
        dialogForTest = AlertDialog.Builder(dialogContext())
            .setTitle(say(R.string.hide_column))
            .setItems(shown.map { columns.titles[it] }.toTypedArray()) { _, which -> hideColumn(document, shown[which]) }
            .setNegativeButton(say(R.string.close), null)
            .show()
    }

    /**
     * Hides [column] from the view only, as desktop LeanRows 0.6.0 does: the
     * file is not changed, nothing is saved, and a sort by the column stays.
     */
    private fun hideColumn(document: Document, column: Int) {
        if (this.document !== document) return
        val columns = document.state.columns
        if (!columns.hide(column)) {
            val note = when {
                column !in columns.titles.indices -> R.string.column_only_data
                columns.isHidden(column) -> R.string.column_already_hidden
                else -> R.string.column_last_shown
            }
            document.columnNote = { say(note) }
            updateStatus(document)
            return
        }
        relayout(document)
        val sortedByIt = document.order?.request?.column == column
        document.columnNote = { say(R.string.column_hid, columns.titles[column]) + if (sortedByIt) say(R.string.column_hid_sorted) else "" }
        updateStatus(document)
    }

    private fun showAllColumns(document: Document) {
        if (this.document !== document) return
        val columns = document.state.columns
        val shown = columns.showAll()
        if (shown) relayout(document)
        val count = columns.titles.size
        document.columnNote = if (shown) {
            { say(R.string.column_showing_all, numbers.format(count)) }
        } else {
            { say(R.string.column_all_shown) }
        }
        updateStatus(document)
    }

    private fun sort(document: Document, request: SortRequest) {
        if (this.document !== document) return
        if (request.column >= document.state.columns.titles.size) return
        val table = document.table
        val folder = File(cacheDir, "sort").apply { mkdirs() }
        val counted = if (table.hasAnchor) table.rowCount else maxOf(table.rowCount, document.shownRows)
        val rows = Sorter.expectedRows(counted, table.scanned, table.scannedBytes, table.source.size)
        Sorter.checkSpace(rows, table.source.size, freeSpaceForTest ?: folder.usableSpace)?.let { refusal ->
            // Written in English in the sort code, as the desktop writes its limits.
            document.sortNote = { refusal }
            updateStatus(document)
            return
        }
        val mine = document.sortGeneration.incrementAndGet()
        document.sorting = request
        document.sortNote = null
        document.columnNote = null
        document.sortProgress = say(R.string.sort_starting, describe(document, request))
        sortCancel.visibility = View.VISIBLE
        updateStatus(document)
        val started = SystemClock.uptimeMillis()
        document.sortThread.execute {
            val cancelled = { !document.current || document.sortGeneration.get() != mine }
            // scripts/measure.sh reads this line.
            Log.i(TAG, "sort started")
            var shown = 0L
            // A sheet sorts its CSV copy, which holds the text the table shows.
            // Numeric order reads the stored values from the workbook instead,
            // as desktop 0.8.0 does, so dates and times sort in time order.
            val keys = if (request.mode == SortMode.NUMERIC) document.workbook?.book?.sortKeys(document.sheet) else null
            val sorter = Sorter(table.source, table.format, request, folder, keys = keys)
            val order = try {
                sorter.run(cancelled) { phase, done, total ->
                    val now = SystemClock.uptimeMillis()
                    if (now - shown >= 100) {
                        shown = now
                        val percent = if (total > 0) done * 100 / total else 0
                        val step = when (phase) {
                            SortPhase.READING -> say(R.string.sort_phase_reading, percent)
                            SortPhase.MERGING -> say(R.string.sort_phase_merging, percent)
                            SortPhase.FINISHING -> say(R.string.sort_phase_finishing, percent)
                        }
                        main.post {
                            if (!cancelled()) {
                                document.sortProgress = say(R.string.sort_progress, describe(document, request), step)
                                updateStatus(document)
                            }
                        }
                    }
                }
            } catch (stopped: SortCancelled) {
                return@execute
            } catch (error: Exception) {
                Log.w(TAG, "sort failed", error)
                main.post { if (!cancelled()) sortEnded(document, null) { say(R.string.sort_failed, error.message.orEmpty()) } }
                return@execute
            }
            // scripts/measure.sh reads this line.
            Log.i(TAG, "sorted ${order.count} rows by column ${request.column + 1} in ${SystemClock.uptimeMillis() - started} ms")
            main.post {
                if (cancelled()) order.close() else sortEnded(document, order, null)
            }
        }
    }

    /** A sort finished: show [order], or keep the view and say [note]. */
    private fun sortEnded(document: Document, order: SortedOrder?, note: (() -> String)?) {
        document.sorting = null
        document.sortNote = note
        sortCancel.visibility = View.GONE
        if (order != null) showOrder(document, order)
        updateStatus(document)
    }

    private fun cancelSort(document: Document) {
        if (document.sorting == null) return
        document.sortGeneration.incrementAndGet()
        sortEnded(document, null) { say(R.string.sort_cancelled) }
    }

    private fun restoreOrder(document: Document) {
        if (document.sorting != null) {
            document.sortGeneration.incrementAndGet()
            document.sorting = null
            sortCancel.visibility = View.GONE
        }
        document.sortNote = null
        if (document.order != null) showOrder(document, null)
        updateStatus(document)
    }

    /** Shows the rows in [order], or in the file's order when it is null, from the top. */
    private fun showOrder(document: Document, order: SortedOrder?) {
        val old = document.order
        // The place in the file's order is where the reader was before the sort.
        if (old == null && order != null) savePlace(document)
        document.order = order
        document.unreached = null
        document.windows.close()
        document.windows = if (order == null) {
            document.rowWindows { first, count -> document.table.rows(first, count) }
        } else {
            document.rowWindows { first, count -> order.rows(first, count) }
        }
        document.shownRows = order?.count ?: document.table.rowCount
        document.state.sortColumn = order?.request?.column ?: -1
        document.state.sortDescending = order?.request?.descending ?: false
        document.state.highlightedRow = -1
        document.lastHitRow = -1
        document.findGeneration.incrementAndGet()
        @Suppress("NotifyDataSetChanged") // Every row changes place.
        document.adapter.notifyDataSetChanged()
        layout.scrollToPositionWithOffset(0, 0)
        header.invalidate()
        // Closed after the reads and searches already queued for it.
        if (old != null) {
            try {
                document.readThread.execute {
                    try {
                        document.findThread.execute { old.close() }
                    } catch (stopped: RejectedExecutionException) {
                        old.close()
                    }
                }
            } catch (stopped: RejectedExecutionException) {
                old.close()
            }
        }
    }

    // Themes and zoom

    private fun systemDark() =
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    private fun chooseTheme(chosen: Theme) {
        chosenTheme = chosen
        saved.theme = chosen
        applyTheme()
    }

    /** Colours every view, the table and the system bars in the current theme. */
    private fun applyTheme() {
        val started = SystemClock.uptimeMillis()
        palette = Palette.of(chosenTheme, systemDark())
        style.apply(palette, zoom)
        for (id in listOf(R.id.root, R.id.toolbar, R.id.find_bar, R.id.status_bar)) findViewById<View>(id).setBackgroundColor(palette.surface)
        findViewById<View>(R.id.table_frame).setBackgroundColor(palette.canvas)
        title.setTextColor(palette.textPrimary)
        status.setTextColor(palette.textSecondary)
        messageText.setTextColor(palette.textPrimary)
        for (id in listOf(R.id.sheet, R.id.find, R.id.open, R.id.more, R.id.find_previous, R.id.find_next, R.id.find_close, R.id.message_open, R.id.sort_cancel)) {
            findViewById<Button>(id).setTextColor(palette.link)
        }
        findText.setTextColor(palette.textPrimary)
        findText.setHintTextColor(palette.textDisabled)
        findText.backgroundTintList = ColorStateList.valueOf(palette.link)
        matchCase.setTextColor(palette.textPrimary)
        matchCase.buttonTintList = ColorStateList.valueOf(palette.link)
        findViewById<ImageButton>(R.id.settings).setImageDrawable(SlidersDrawable(dp(20), palette.link))
        val (left, right) = Palette.dot(chosenTheme)
        themeButton.setImageDrawable(DotDrawable(left, right, dp(14), dp(1).toFloat().coerceAtLeast(1f)))
        labelThemeButton()
        if (windowPalette == null) windowPalette = Palette.of(Theme.SYSTEM, systemDark())
        if (palette != windowPalette) {
            windowPalette = palette
            window.setBackgroundDrawable(ColorDrawable(palette.canvas))
            @Suppress("DEPRECATION")
            window.statusBarColor = palette.surface
            @Suppress("DEPRECATION")
            window.navigationBarColor = palette.surface
            lightBars(!palette.dark)
        }
        header.invalidate()
        for (index in 0 until list.childCount) list.getChildAt(index).invalidate()
        settingsSheet?.let { colourSheet(it) }
        Choreographer.getInstance().postFrameCallback {
            // scripts/measure.sh reads this line.
            Log.i(TAG, "theme applied in ${SystemClock.uptimeMillis() - started} ms")
        }
    }

    @Suppress("DEPRECATION")
    private fun lightBars(light: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            val both = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (light) both else 0, both)
        } else {
            val both = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            val flags = window.decorView.systemUiVisibility and both.inv()
            window.decorView.systemUiVisibility = if (light) flags or both else flags
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun dialogContext() = ContextThemeWrapper(
        this,
        when (palette) {
            Palette.DARK -> R.style.Dialog_Dark
            Palette.DIM -> R.style.Dialog_Dim
            Palette.DUSK -> R.style.Dialog_Dusk
            else -> R.style.Dialog_Light
        },
    )

    private fun menuContext() = ContextThemeWrapper(
        this,
        when (palette) {
            Palette.DARK -> R.style.Menu_Dark
            Palette.DIM -> R.style.Menu_Dim
            Palette.DUSK -> R.style.Menu_Dusk
            else -> R.style.Menu_Light
        },
    )

    /**
     * Zooms the table only, keeping the first row on screen in place. As in
     * desktop LeanRows 0.5.1 only the rows and their titles change: the row
     * views on screen are bound again in place, in one layout pass, and each
     * width comes from the one it was sized at.
     */
    private fun setZoom(level: Double) {
        if (level == zoom) return
        val started = SystemClock.uptimeMillis()
        val factor = (level / zoom).toFloat()
        zoom = level
        saved.zoom = level
        style.apply(palette, zoom)
        val first = layout.findFirstVisibleItemPosition()
        document?.let { document ->
            document.state.columns.zoomTo(level)
            document.state.offsetX *= factor
            document.state.clampOffset()
            document.adapter.notifyItemRangeChanged(0, document.adapter.itemCount)
            if (first >= 0) layout.scrollToPositionWithOffset(first, 0)
        }
        header.requestLayout()
        header.invalidate()
        settingsSheet?.findViewById<TextView>(R.id.zoom_value)?.text = say(R.string.zoom_percent, Zoom.percent(zoom))
        Choreographer.getInstance().postFrameCallback {
            // scripts/measure.sh reads this line.
            Log.i(TAG, "zoom ${Zoom.percent(zoom)}% applied in ${SystemClock.uptimeMillis() - started} ms")
        }
    }

    private val themeChoices = listOf(
        R.id.theme_system to Theme.SYSTEM,
        R.id.theme_light to Theme.LIGHT,
        R.id.theme_dark to Theme.DARK,
        R.id.theme_dim to Theme.DIM,
        R.id.theme_dusk to Theme.DUSK,
    )

    /** The installed version, such as 0.4.0. */
    private fun versionName(): String {
        val info = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        return info.versionName.orEmpty()
    }

    private val languageChoices = listOf(
        R.id.language_system to LanguageChoice.SYSTEM,
        R.id.language_english to LanguageChoice.ENGLISH,
        R.id.language_chinese to LanguageChoice.CHINESE_SIMPLIFIED,
        R.id.language_japanese to LanguageChoice.JAPANESE,
    )

    /** The settings sheet: theme, zoom, language and the version, at the bottom of the screen. */
    private fun showSettings() {
        placesNote = R.string.places_note
        val sheet = Dialog(dialogContext())
        sheet.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        sheet.setContentView(R.layout.settings_sheet)
        sheet.window?.let { window ->
            window.setGravity(Gravity.BOTTOM)
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val choices = sheet.findViewById<RadioGroup>(R.id.theme_choices)
        for ((id, choice) in themeChoices) {
            val button = sheet.findViewById<RadioButton>(id)
            val (left, right) = Palette.dot(choice)
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(DotDrawable(left, right, dp(12), 1f), null, null, null)
            button.isChecked = choice == chosenTheme
        }
        choices.setOnCheckedChangeListener { _, checked ->
            themeChoices.firstOrNull { it.first == checked }?.let { (_, chosen) -> if (chosen != chosenTheme) chooseTheme(chosen) }
        }
        for ((id, choice) in languageChoices) sheet.findViewById<RadioButton>(id).isChecked = choice == chosenLanguage
        sheet.findViewById<RadioGroup>(R.id.language_choices).setOnCheckedChangeListener { _, checked ->
            languageChoices.firstOrNull { it.first == checked }?.let { (_, chosen) -> if (chosen != chosenLanguage) chooseLanguage(chosen) }
        }
        labelSheet(sheet)
        sheet.findViewById<TextView>(R.id.zoom_value).text = say(R.string.zoom_percent, Zoom.percent(zoom))
        sheet.findViewById<View>(R.id.zoom_in).setOnClickListener { setZoom(Zoom.step(zoom, 1)) }
        sheet.findViewById<View>(R.id.zoom_out).setOnClickListener { setZoom(Zoom.step(zoom, -1)) }
        sheet.findViewById<View>(R.id.zoom_reset).setOnClickListener { setZoom(Zoom.step(zoom, 0)) }
        sheet.findViewById<View>(R.id.places_forget).setOnClickListener {
            placesNote = if (forgetPlaces()) R.string.places_forgotten else R.string.places_failed
            labelSheet(sheet)
        }
        sheet.findViewById<View>(R.id.settings_close).setOnClickListener { sheet.dismiss() }
        sheet.setOnDismissListener { if (settingsSheet === sheet) settingsSheet = null }
        colourSheet(sheet)
        settingsSheet = sheet
        sheet.show()
    }

    /**
     * Puts the sheet's text in [words]. Each language is named in itself, as
     * on the desktop, and marked with its locale so TalkBack reads it in that
     * language and its characters are drawn in that language's forms.
     */
    private fun labelSheet(sheet: Dialog) {
        sheet.findViewById<TextView>(R.id.settings_title).text = say(R.string.settings)
        sheet.findViewById<Button>(R.id.settings_close).apply {
            text = say(R.string.close)
            contentDescription = say(R.string.close_settings)
        }
        sheet.findViewById<TextView>(R.id.theme_label).text = say(R.string.theme)
        for ((id, choice) in themeChoices) sheet.findViewById<RadioButton>(id).text = say(choice.title)
        sheet.findViewById<TextView>(R.id.zoom_label).text = say(R.string.zoom)
        sheet.findViewById<View>(R.id.zoom_out).contentDescription = say(R.string.zoom_out)
        sheet.findViewById<View>(R.id.zoom_in).contentDescription = say(R.string.zoom_in)
        sheet.findViewById<Button>(R.id.zoom_reset).text = say(R.string.zoom_reset)
        sheet.findViewById<TextView>(R.id.language_label).text = say(R.string.language)
        sheet.findViewById<RadioButton>(R.id.language_system).text = say(R.string.language_system)
        sheet.findViewById<RadioButton>(R.id.language_english).text = inLocale(say(R.string.language_english), Language.ENGLISH)
        sheet.findViewById<RadioButton>(R.id.language_chinese).text = inLocale(say(R.string.language_chinese), Language.CHINESE_SIMPLIFIED)
        sheet.findViewById<RadioButton>(R.id.language_japanese).text = inLocale(say(R.string.language_japanese), Language.JAPANESE)
        sheet.findViewById<TextView>(R.id.places_label).text = say(R.string.places)
        sheet.findViewById<TextView>(R.id.places_note).text = say(placesNote)
        sheet.findViewById<Button>(R.id.places_forget).text = say(R.string.places_forget)
        sheet.findViewById<TextView>(R.id.settings_version).text = say(R.string.settings_version, versionName())
    }

    private fun inLocale(text: String, language: Language): CharSequence =
        SpannableString(text).apply { setSpan(LocaleSpan(Locale.forLanguageTag(language.tag)), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }

    private fun colourSheet(sheet: Dialog) {
        sheet.window?.setBackgroundDrawable(ColorDrawable(palette.surface))
        sheet.findViewById<TextView>(R.id.settings_title).setTextColor(palette.textPrimary)
        sheet.findViewById<TextView>(R.id.zoom_value).setTextColor(palette.textPrimary)
        sheet.findViewById<TextView>(R.id.places_note).setTextColor(palette.textPrimary)
        for (id in listOf(R.id.theme_label, R.id.zoom_label, R.id.language_label, R.id.places_label, R.id.settings_version)) sheet.findViewById<TextView>(id).setTextColor(palette.textSecondary)
        for (id in listOf(R.id.settings_close, R.id.zoom_in, R.id.zoom_out, R.id.zoom_reset, R.id.places_forget)) sheet.findViewById<Button>(id).setTextColor(palette.link)
        for (id in themeChoices.map { it.first } + languageChoices.map { it.first }) {
            val button = sheet.findViewById<RadioButton>(id)
            button.setTextColor(palette.textPrimary)
            button.buttonTintList = ColorStateList.valueOf(palette.link)
        }
    }

    // Window

    @Suppress("DEPRECATION")
    private fun layOutEdgeToEdge() {
        if (Build.VERSION.SDK_INT < 30) return
        // Android 15 and later always draw behind the bars; doing the same from
        // Android 11 keeps one code path for insets and the keyboard.
        window.setDecorFitsSystemWindows(false)
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime(),
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            WindowInsets.CONSUMED
        }
    }

    private fun megabytes(bytes: Long) = say(R.string.size_megabytes, numbers.format(bytes / (1024 * 1024)))

    /** [id] in the interface language, filled in with [values]. */
    private fun say(id: Int, vararg values: Any): String = words.getString(id, *values)

    private fun labelThemeButton() {
        val name = themeName(chosenTheme)
        themeButton.contentDescription = say(R.string.theme_accessible, name)
        themeButton.tooltipText = say(R.string.theme_tooltip, name)
    }

    // Language

    /** The phone's first language, such as en-US or zh-Hans-CN. */
    private fun systemLanguageTag(): String = Resources.getSystem().configuration.locales[0].toLanguageTag()

    /**
     * The interface text in [language]: the activity's own resources when
     * Android picked that table for them, as it does for the phone's
     * language, or else the same resources read in [language]'s locale.
     */
    private fun wordsIn(language: Language): Resources {
        if (resources.getString(R.string.language_tag) == language.tag) return resources
        val configuration = Configuration(resources.configuration)
        configuration.setLocales(LocaleList(Locale.forLanguageTag(language.tag)))
        return createConfigurationContext(configuration).resources
    }

    /** Puts the interface text in [words] on the views the layout made. */
    private fun label() {
        findViewById<Button>(R.id.sheet).text = say(R.string.sheet)
        findViewById<Button>(R.id.find).text = say(R.string.find)
        findViewById<Button>(R.id.open).text = say(R.string.open)
        findViewById<View>(R.id.settings).contentDescription = say(R.string.settings)
        findViewById<View>(R.id.more).contentDescription = say(R.string.more)
        findText.hint = say(R.string.find_hint)
        matchCase.text = say(R.string.match_case)
        findViewById<View>(R.id.find_previous).contentDescription = say(R.string.find_previous)
        findViewById<View>(R.id.find_next).contentDescription = say(R.string.find_next)
        findViewById<Button>(R.id.find_close).text = say(R.string.close)
        sortCancel.text = say(R.string.cancel)
        findViewById<Button>(R.id.message_open).text = say(R.string.open_file)
        header.contentDescription = say(R.string.header_description)
    }

    /**
     * A Language choice from the settings sheet, as on the desktop: saved
     * next to the theme and shown at once, keeping the open file, the place
     * in it, the sort and the hidden columns.
     */
    private fun chooseLanguage(choice: LanguageChoice) {
        chosenLanguage = choice
        saved.language = choice
        val next = wordsIn(choice.resolve(systemLanguageTag()))
        if (next.getString(R.string.language_tag) == words.getString(R.string.language_tag)) return
        words = next
        label()
        labelThemeButton()
        messageWords?.let { messageText.text = it() }
        val names = columnNames()
        style.names = names
        document?.let { document ->
            document.state.columns.rename(names)
            relayout(document)
            updateStatus(document)
        }
        settingsSheet?.let { labelSheet(it) }
    }

    /** "Dusk", or "System (Dark)", so the name never depends on colour alone. */
    private fun themeName(theme: Theme): String =
        if (theme == Theme.SYSTEM) say(R.string.theme_system_resolved, say(theme.shown(systemDark()).title)) else say(theme.title)

    /** The table's own column titles in the interface language. */
    private fun columnNames(): ColumnNames {
        // A row's description is built on every bind, so its templates are
        // cut once here instead of formatted each time.
        val row = words.getString(R.string.accessible_row).split("%1\$s")
        val cellsTemplate = words.getString(R.string.accessible_row_cells)
        val cells = cellsTemplate.split("%1\$s", "%2\$s")
        val inOrder = cells.size == 3 && cellsTemplate.indexOf("%1\$s") < cellsTemplate.indexOf("%2\$s")
        return ColumnNames(
            say(R.string.row_column),
            say(R.string.preview_column),
            { say(R.string.data_column, it) },
            { number -> if (row.size == 2) row[0] + number + row[1] else say(R.string.accessible_row, number) },
            { number, text -> if (inOrder) cells[0] + number + cells[1] + text + cells[2] else say(R.string.accessible_row_cells, number, text) },
        )
    }

    private fun readFully(source: ByteSource, into: ByteArray) {
        var filled = 0
        while (filled < into.size) {
            val read = source.read(filled.toLong(), into, filled, into.size - filled)
            if (read <= 0) throw IOException("the file ended early")
            filled += read
        }
    }

    // For instrumented tests.
    internal val tableForTest: Table? get() = document?.table
    internal val listForTest: RecyclerView get() = list
    internal val statusForTest: String get() = status.text.toString()
    internal val messageForTest: String? get() = if (message.visibility == View.VISIBLE) messageText.text.toString() else null
    internal val stateForTest: TableState? get() = document?.state
    internal var dialogForTest: AlertDialog? = null
        private set
    internal var popupForTest: PopupMenu? = null
        private set
    internal val sortedForTest: SortedOrder? get() = document?.order
    internal val sortingForTest: Boolean get() = document?.sorting != null
    internal fun goToRowForTest(number: Long) = goTo(number - 1)
    internal val paletteForTest: Palette get() = palette
    internal val themeForTest: Theme get() = chosenTheme
    internal val languageForTest: LanguageChoice get() = chosenLanguage
    internal val wordsForTest: Resources get() = words
    internal val zoomForTest: Double get() = zoom

    /** Row views made since the activity started; a zoom step should reuse them. */
    private var rowViewsMade = 0
    internal val rowViewsMadeForTest: Int get() = rowViewsMade
    internal val dotForTest: Pair<Int, Int> get() = Palette.dot(chosenTheme)
    internal val settingsForTest: Dialog? get() = settingsSheet

    /** Stands in for the cache's free space in tests. */
    internal var freeSpaceForTest: Long? = null

    companion object {
        private const val TAG = "LeanRows"
        private const val REQUEST_OPEN = 1

        /** The remembered places, in the folder that no backup copies. */
        internal const val PLACES_FILE = "places.txt"

        /** Holds every scan until it opens. */
        @Volatile internal var scanGateForTest: java.util.concurrent.CountDownLatch? = null

        /** The bytes a file's kind is told from. */
        private const val SAMPLE_BYTES = 4096
        private val PICKER_TYPES = arrayOf(
            "text/csv",
            "text/comma-separated-values",
            "text/tab-separated-values",
            "application/x-ndjson",
            "application/jsonl",
            "text/plain",
            XlsxBook.MIME_TYPE,
            "application/octet-stream",
        )
    }
}
