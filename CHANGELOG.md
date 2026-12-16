# Changelog

What changed in each release of LeanRows for Android. The notes for each
GitHub release are the entry below, and the tag message has the same text.

## 0.4.0 - 2026-12-15

LeanRows for Android 0.4.0 opens CSV files separated by semicolons, tabs or
pipes and text in Windows-1252, and sorts Excel sheets, as desktop
LeanRows 0.8.0 does. Its interface is in Simplified Chinese and Japanese
too, as the desktop's is since 0.7.0.

Not public on Google Play yet. This build is for testing on a phone.

### Separators

- A `.csv` file separated by semicolons, tabs or pipes opens in columns.
  The first 64 KiB of the file decide, with the desktop's rules. A first
  line such as `sep=;` decides it and stays a row.
- The status line names a separator that is not the comma, and says whether
  it was detected, came from the `sep=` line or was chosen.
- More > Separator reads the open CSV or TSV file again with a comma,
  semicolon, tab or pipe. The file is not changed.

### Text encodings

- A file whose first 64 KiB are not UTF-8, and hold no UTF-8 character of
  two or more bytes, is read as Windows-1252, as on the desktop. The status
  line then names the encoding.
- More > Encoding reads the open file again as UTF-8 or Windows-1252.
- A UTF-8 byte order mark at the start of a file no longer shows in the
  first cell, and a quote right after it opens the first field.

### Sorting Excel sheets

- A sheet sorts by a tapped column title, as a CSV file does. Text order
  uses the text the sheet shows. Numeric order uses the stored values, so
  dates and times sort in time order among the numbers; booleans, errors
  and text follow, and empty cells come last.

### Languages

- The interface is in Simplified Chinese and Japanese too, with the
  desktop's own text. Text that exists only on the phone is still in
  English.
- Settings > Language: System, English, 简体中文, 日本語. System follows the
  phone. A choice applies at once and keeps the open file and the place in
  it. Settings from 0.3.0 follow the phone, so an English phone sees no
  change.
- On a narrow screen, toolbar buttons that do not fit move into the More
  menu, and Match case moves under the find box.

### Settings

- The settings sheet shows the app's version. There is no update check; the
  app has no network access.

### Measured

On a GitHub Actions API 34 emulator (x86_64, no GPU), release builds of
0.3.0 and of the 0.4.0 code measured the same way in one run, taking
turns:

| Measure | 0.3.0 | 0.4.0 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 218,724 | 249,832 |
| Cold start to first frame, weather-stations.csv (ms, median of 18) | 686 | 699.5 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 910.5 | 889 |
| The same, minus an empty app's first frame (ms) | 358 | 337 |
| large-multiline.csv (100,001 rows) drawn after a cold start (ms, median of 8) | 984.5 | 954.5 |
| shuffled-1000000.csv (1,000,001 rows) drawn after a cold start (ms, median of 8) | 988 | 1,002.5 |
| App memory (PSS) after large-multiline.csv (KB, median of 8) | 26,159 | 26,247.5 |
| Janky frames over 10 swipes, share of all frames (software GPU) | 66.22% | 65.03% |
| Find next, no match, 100,001 rows (ms, median of 4) | 278.5 | 316 |
| Find previous, no match, 100,001 rows (ms, median of 4) | 112.5 | 106.5 |
| Sorting 1,000,001 rows by the first column (ms) | 822 | 756 |
| large-weather.xlsx (100,001 rows) drawn after a cold start (ms, median of 3) | 3,064 | 2,989 |

From CI run 49682669236. The APK grows by 31,108 bytes (14%): the
interface text moved into string resources, the Chinese and Japanese
text, and the separator and encoding code. The bundle grows from 480,708
to 519,489 bytes, and what Google Play sends an arm64 phone from 411,378
to 457,406 bytes.

Find with no match was also timed 16 times per build on one emulator, in
four runs. Find next took 0% to 13% longer than in 0.3.0, and Find
previous from 3% less to 13% more. Find reads the file with the same loop
as in 0.3.0, and the search thread's own CPU time was within 0% to 9% of
0.3.0's. The rest is time the search thread was not running: it waited
while other threads ran, among them the app's drawing, and while the
runner used the CPUs for its own work. That time changed from run to run:
two builds of 0.4.0 that differ only in how Find keeps its read buffers
measured as far apart as 0.3.0 and 0.4.0.

### Known gaps

- A semicolon or pipe file shared with no name and no CSV type opens as text
  lines.
- Excel sheets compare whole cells; the desktop keeps 1 KiB of a cell for
  its sort key. Serials 0 and 60 show as 1899-12-31 and 1900-03-01, so text
  order puts them elsewhere than on the desktop.
- Some status words and what TalkBack reads for a row are in English in
  the Chinese and Japanese interface.
- The fast scroller is not drawn in the theme's colours.
- Hidden cells are still read with their row; they are only not drawn.
- Find with no match took up to 13% longer than in 0.3.0 in most emulator
  runs (see above). During a search the app's drawing thread ran a few
  milliseconds longer than in 0.3.0; what it drew was not traced.
- Start time and jank were measured on an emulator without a GPU, not on a
  phone.

Still no permissions and no network.

## 0.3.0 - 2026-11-18

LeanRows for Android 0.3.0 hides columns from the view, as desktop LeanRows
0.6.0 does, copies whole rows, and zooms without changing column widths, as
desktop 0.5.1 does.

Not on Google Play yet. This build is for testing on a phone.

### Hide columns

- Long-press a column title and choose Hide column. The same menu still has
  the text and numeric sort orders, and Show all columns brings every hidden
  column back.
- The More menu (⋮) has Hide column…, with a list of the shown columns, and
  Show all columns.
- Hiding a column changes the view only. The file is not changed and nothing
  is saved. Another file or another sheet shows every column.
- The last shown column cannot be hidden, so JSON Lines and log files, which
  show one Preview column, have nothing to hide.
- Hidden columns are left out of sideways panning, of Copy row and of what
  TalkBack reads for a row.
- Sort by a column and then hide it, and the rows stay in that order. The
  status line marks the sorted column as hidden and counts the hidden
  columns.
- Find still searches whole rows, hidden columns included, and says so while
  it shows a result.
- CSV, TSV and Excel sheets all work. Sheet columns keep their letters.

### Copy row

- Tap a cell. Besides Copy, the dialog has Copy row: the row number and every
  cell, separated by tabs, as desktop LeanRows copies a row.

### Zoom

- Column widths come back exactly when you zoom in and out.
- A zoom step redraws the rows on screen in place instead of making them
  again.

### Release files

- The release files carry a build provenance attestation. Check a download
  with `gh attestation verify <file> --repo abooodbah/leanrows-android`. This
  shows the file was built by this repository's release workflow from the
  tag. It is not code signing.

### Measured

On a GitHub Actions API 34 emulator (x86_64, no GPU), 0.2.0 and 0.3.0
release builds measured the same way in one run:

| Measure | 0.2.0 | 0.3.0 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 216,556 | 218,796 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 9) | 820 | 777 |
| The same, minus an empty app's first frame (ms) | 392 | 349 |
| large-multiline.csv (100,001 rows) drawn after a cold start (ms, median of 3) | 768 | 734 |
| App memory (PSS) after large-multiline.csv (KB, median of 3) | 26,181 | 26,162 |
| Find previous, no match, 100,001 rows (ms) | 101 | 102 |
| Sorting 1,000,001 rows by the first column (ms) | 787 | 787 |
| 13 zoom changes, median until the next frame (ms) | 16 | 16 |

From CI run 44387335223. Three other runs of the same comparison (44383486528,
44387328730, 44337327373) put the rows drawn minus the empty app at 474 and
540, 239 and 254, and 546 and 514 ms: the two versions are within the
emulator's spread of each other.

### Known gaps

- The fast scroller is not drawn in the theme's colours.
- Hidden cells are still read with their row; they are only not drawn.
- Sorting does not work on Excel sheets yet; the app says so.
- Start time and jank were measured on an emulator without a GPU, not on a
  phone.

Still no permissions and no network.

## 0.2.0 - 2026-11-05

LeanRows for Android 0.2.0 sorts a whole file by any column, as desktop
LeanRows 0.4.0 does, and has LeanMark's five themes and a settings sheet.

Not on Google Play yet. This build is for testing on a phone.

### Sorting

- Tap a column title to sort the whole file by it. Tap it again to reverse
  the order. The sorted column shows an arrow.
- Long-press a title for text or numeric order. Tap Row to go back to the
  file's own order. The More menu (⋮) has the same commands and Sort by
  column.
- Text order compares the field's bytes, case sensitively. Numeric order
  compares integers, decimals and exponents exactly. Numbers come first,
  then text, then empty values, in both directions. Equal values keep the
  file's order.
- Rows keep their own numbers from the file. Find and Go to row use them.
- Cancel, next to the progress, stops a sort and keeps the view you had.
- A sort uses at most about 8 MB of memory. Its temporary files go in the
  app's cache and are removed as soon as they are no longer needed, also if
  the app is closed. A sort that would not fit in the free space is refused
  before it starts, with a message that says how much it needs.
- Excel sheets are not sorted yet; the app says so.

### Themes and settings

- Five themes: System, Light, Dark, Dim and Dusk, with LeanMark's colours.
- The theme button shows the theme as a coloured dot and names it when you
  press and hold it. A tap moves to the next theme.
- The settings button opens a sheet with the theme and the zoom of the
  table, from 50% to 300%. Zoom enlarges the table only.
- Both are remembered.
- Go to row moved to the More menu.

### Faster and smaller

- Find previous reads the file about once. It read the same file many
  times over before.
- Switching the phone between light and dark no longer opens the file
  again; you keep your place.
- The APK is smaller: Kotlin metadata files and other languages' strings
  from a library are left out.

Still no permissions and no network.
