# Changelog

What changed in each release of LeanRows for Android. The notes for each
GitHub release are the entry below, and the tag message has the same text.

## Unreleased

## 0.5.0 - 2026-12-30

LeanRows for Android 0.5.0 opens a file where you stopped the last time,
and reads large files to the end in less time.

Not public on Google Play yet. This build is for testing on a phone.

### Reopening a file

- A file opens where you stopped: at the same top row, first column and, in
  a workbook, sheet. The place is saved when the app goes to the background.
  A row deep in a large file is shown at once, before the rows above it are
  counted.
- The app keeps numbers and hashes for the last 1,000 files, in its private
  storage: no file names, no addresses and no text.
- Settings > Forget all remembered places removes them. In Chinese and
  Japanese the group title, the button and the message that follows it are
  the desktop's text; the note under the title is still in English.

### Speed

- The first rows are read while the file opens, so they are in the first
  screen. Row ends are found with fewer checks and without an object for
  each row.
- On a GitHub Actions API 34 emulator, against 0.4.0, medians of builds that
  take turns, each with 1,000 remembered places:

| Measure | 0.4.0 | 0.5.0 |
| --- | ---: | ---: |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 1,026.5 | 834 |
| large-multiline.csv (100,001 rows) drawn (ms, median of 8) | 1,062.5 | 863 |
| shuffled-1000000.csv (1,000,001 rows) drawn (ms, median of 8) | 1,077.5 | 830.5 |
| Indexing shuffled-1000000.csv (ms, median of 8) | 390.5 | 140.5 |
| App memory (PSS) after shuffled-1000000.csv (KB, median of 8) | 53,914.5 | 22,720.5 |

Still no permissions and no network.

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
| Release APK, all ABIs (bytes) | 218,724 | 249,784 |
| Cold start to first frame, weather-stations.csv (ms, median of 18) | 667.5 | 682.5 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 891.5 | 874 |
| The same, minus an empty app's first frame (ms) | 359 | 342 |
| large-multiline.csv (100,001 rows) drawn after a cold start (ms, median of 8) | 944 | 896 |
| shuffled-1000000.csv (1,000,001 rows) drawn after a cold start (ms, median of 8) | 940 | 997.5 |
| App memory (PSS) after large-multiline.csv (KB, median of 8) | 25,860.5 | 26,147.5 |
| Janky frames over 10 swipes, share of all frames (software GPU) | 63.63% | 64.44% |
| Find next, no match, 100,001 rows (ms, median of 4) | 284.5 | 334.5 |
| Find previous, no match, 100,001 rows (ms, median of 4) | 148 | 150.5 |
| Sorting 1,000,001 rows by the first column (ms) | 826 | 828 |
| large-weather.xlsx (100,001 rows) drawn after a cold start (ms, median of 3) | 3,023 | 3,037 |

From CI run 49715935237. The APK grows by 31,060 bytes (14%): the
interface text moved into string resources, the Chinese and Japanese
text, and the separator and encoding code. The bundle grows from 480,708
to 519,479 bytes, and what Google Play sends an arm64 phone from 411,378
to 457,394 bytes.

Find with no match was also timed 16 times per build on one emulator
(run 49719264276). While 0.4.0 was tested, its find bar showed a tapped
button's press late, so each search drew one frame more than in 0.3.0;
this release has the fix. With it, Find next took 346.5 ms against
331.5 ms in 0.3.0 (4.5% longer, and longer in 8 of 16 rounds), and Find
previous 157.5 ms against 149.5 ms (5.4% longer, in 9 of 16 rounds). In
the 4 rounds of the run above Find next took 18% longer. Find reads the
file with the same loop as in 0.3.0, and the search thread's own CPU time
was within 0% to 9% of 0.3.0's. The cause of the rest was not found.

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
- Find with no match took about 5% longer than in 0.3.0 over 16 rounds on
  the emulator, and Find next 18% longer over 4 rounds (see above). The
  cause was not found.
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
