# Progress

Updated with every merge. The next session starts here.

## Plan for 0.4.0

Started 2026-12-15. The app is at 0.3.0 (2026-11-18). Since then `main`
changed only the Play description, the README, the site and the
screenshots (#37, #38). Work in this order, one pull request per change,
each merged when CI is green. Tests first: the failing tests go in their
own commit before the change. The budgets job measures every pull request
against `main` on the same emulator.

1. This plan.
2. Budgets: open `large-multiline.csv` (100,001 rows) and the generated
   1,000,001-row CSV several times on each build, taking turns, and report
   the median and the range. Separator detection must not make a plain
   comma file open more slowly, and one run each is too few to tell.
3. Interface text into string resources. Most of the status line, the
   dialogs and the messages are written in the Kotlin code. They move to
   `strings.xml` with no visible change, so later steps add their text there
   and the translations can cover it.
4. The app's version in the settings sheet, as desktop 0.8.0 shows it. No
   update check (see below).
5. A UTF-8 byte order mark at the start of a file is not data, as in
   desktop 0.8.0: it no longer shows in the first cell, and a quote right
   after it opens the first field. Sorting and Find do not see it either.
6. Separators from desktop 0.8.0 (ADR 0006): a `.csv` file separated by
   semicolons, tabs or pipes opens in columns. A Kotlin port of the
   desktop's `separator.rs`, with its rules exactly: a sample of the first
   64 KiB and at most 256 records, a `sep=` first line decides, the 90% fit
   rule, the decimal comma tie-break, the comma as the default. The
   desktop's test cases are ported with their inputs. The status line names
   a separator that is not the comma, as the desktop's status bar does:
   "Separator: semicolon (detected)", "(from the sep= line)" or "(chosen)".
7. More > Separator, from desktop 0.8.0: comma, semicolon, tab or pipe for
   an open `.csv` or `.tsv` file. The file is read again with that
   separator; it is not changed.
8. Windows-1252 text, from desktop 0.8.0: a file whose first 64 KiB are not
   valid UTF-8 and hold no UTF-8 character of two or more bytes is read as
   Windows-1252. The status line names the encoding. Cells, Copy, Copy row,
   sorting and TalkBack use the decoded text, and Find looks for the
   query's Windows-1252 bytes.
9. More > Encoding, from desktop 0.8.0: UTF-8 or Windows-1252 for an open
   text file.
10. Sorting `.xlsx` sheets, from desktop 0.8.0, with the same text and
    number order as CSV sorting already uses on the phone. Numeric order
    uses the stored values, as on the desktop: the owner chose this on
    2026-12-15.
11. Simplified Chinese and Japanese, from desktop 0.7.0: `values-zh-rCN`
    (`zh-SG` and `zh-Hans` fall back to it) and `values-ja`, with strings
    taken only from the desktop's tables at the release tags. Strings that
    exist only on Android stay in English and are listed in the pull
    request. A Language choice in the settings sheet (System, English,
    简体中文, 日本語), saved next to the theme. Settings saved by 0.3.0 have
    no language, so the app follows the phone, and an English phone sees no
    change. Emulator tests check the settings sheet and the main screen at
    320 dp width in Chinese and Japanese.
12. Version 0.4.0: the version bump pull request, then the tag, the release
    files and the Play bundle run.
13. After the release: the README, the site and the screenshots, as #38 did
    for 0.3.0, and the Play description in `fastlane/metadata/android/`.

Measurements for each step come from the budgets job, release builds of
`main` and the branch on one API 34 emulator, as before. For separator
detection the numbers that matter are the open times of the two large
comma files, the indexing time and the scrolling frames from
`dumpsys gfxinfo`, on `main` and the branch in the same run.

## Desktop changes since 0.3.0

Desktop releases after 2026-11-18, from the desktop `CHANGELOG.md` and
`docs/releases/` at the tags: 0.7.0 (2026-11-25), 0.8.0 (2026-12-01) and
0.9.0 (2026-12-05). Ported from the tags, not from the desktop's `main`.

| Desktop | Change | On Android |
| --- | --- | --- |
| 0.7.0 | The interface in Simplified Chinese and Japanese: toolbar, menus, dialogs, settings, status bar, screen reader names | Port (step 11), with the desktop's strings only. Text that exists only on Android stays in English |
| 0.7.0 | System follows the display language: Japanese and Simplified Chinese pick their tables; every other language, Traditional Chinese included, keeps English | Port: Android picks the resources from the phone's languages. `zh-TW`, `zh-HK` and `zh-Hant` keep English |
| 0.7.0 | Language in settings: System, English, 简体中文, 日本語; applies at once; saved next to the theme | Port: Language in the settings sheet, saved next to the theme. It applies at once and keeps the open file and the place in it |
| 0.7.0 | The keyboard shortcut list is translated | Not needed: no shortcut list on a phone |
| 0.8.0 | Settings show which version is running | Port (step 4) |
| 0.8.0 | Optional update check, off by default | Skipped: the app has no network permission and Google Play updates it |
| 0.8.0 | `.csv` files separated by semicolons, tabs or pipes open in columns; detected from the first 64 KiB | Port (step 6) |
| 0.8.0 | The status bar names a separator that is not the comma and how it was chosen | Port: a part of the status line, which wraps on a narrow screen, so there is room |
| 0.8.0 | More > Separator for an open `.csv` or `.tsv` file; Reload keeps a chosen one | Port (step 7). The app has no Reload: opening the file again detects again, as the desktop does for a new open |
| 0.8.0 | Windows-1252 text, detected from the first 64 KiB; the status bar names the encoding; Copy, sorting and screen reader names use the decoded text; Find looks for the query's Windows-1252 bytes and says when a character has none | Port (step 8). CSV files saved by Excel on Western European Windows are often in this encoding, and they reach phones by mail and cloud folders |
| 0.8.0 | More > Encoding: UTF-8 or Windows-1252 | Port (step 9) |
| 0.8.0 | A UTF-8 byte order mark no longer shows in the first cell; a quote right after it opens the first field; sorting and Find do not see it | Port (step 5) |
| 0.8.0 | `.xlsx` sheets sort like CSV files, text or numeric, with Restore source order and Cancel sort; the sort reads the sheet once and keeps the shown text in temporary files | Port (step 10). The app already writes the sheet as CSV into its cache, so a sheet sorts as that CSV file does, and a sorted sheet scrolls without reading the workbook again |
| 0.8.0 | `.xlsx` numeric order uses the stored number of numeric cells, so dates and times sort in time order among the numbers | Port (step 10), as the owner decided: numbers by their stored value and dates, times and date-times by their stored serial, so they sort among the numbers in time order; booleans, errors and other text follow the numbers, and empty cells come last. The comparison is the phone's CSV numeric order. A numeric sort reads the sheet once more for the stored values, into a temporary file in the sort folder |
| 0.8.0 | `.xlsx` sort keys are cut at 1 KiB per cell and 4 KiB per row | Differs: the phone compares the whole cell, as its CSV sort does, in text and numeric order. Text order also differs for serials 0 and 60, which the phone shows as 1899-12-31 and 1900-03-01 (the desktop shows 1900-01-00 and 1900-02-29) |
| 0.9.0 | Linux and macOS previews | Skipped: they are desktop packages |
| 0.9.0 | Alt+Page Down and Alt+Page Up open the next and previous sheet | Not needed: keyboard shortcuts. The Sheet button lists the sheets |
| 0.9.0 | Each package carries `THIRD_PARTY_NOTICES.md` for its Rust crates | Not ported: the APK has no Rust crates. Its one library, AndroidX RecyclerView with what it brings, is under the Apache 2.0 licence; whether the APK should carry a notices file is left to the maintainer (Known gaps) |
| 0.9.0 | A Windows search could fail to start while another removed its scratch marker | Not needed: Find on Android keeps no scratch files |

## Plan for 0.3.0 (done)

Started 2026-11-18. The app is at 0.2.0 (2026-11-06). Work in this order,
one pull request per change, each merged when CI is green. Tests first: the
failing tests go in their own commit before the change. The budgets job
measures every pull request against main on the same emulator.

1. This plan.
2. Copy row: the cell dialog gets a Copy row button that copies the row
   number and every cell, separated by tabs, as desktop `Ctrl+C` copies a
   row. The app has no row copy yet, and desktop 0.6.0 leaves hidden columns
   out of copies, so this comes first.
3. Hide columns, from desktop 0.6.0 (see below). Long press on a column
   title keeps its sort orders and gains Hide column and Show all columns.
   The More menu gets Hide column, which lists the shown columns, and Show
   all columns.
4. Zoom, from desktop 0.5.1: each column keeps the width it was sized at,
   so zooming in and out does not make widths drift, and a zoom step
   rebinds the rows on screen in one layout pass instead of dropping and
   rebuilding every row view. The budgets job measures a run of zoom steps
   with `dumpsys gfxinfo` on main and the branch.
5. Build provenance attestations in `release.yml`, as the desktop repos got
   on 2026-11-18, and a README line on `gh attestation verify`.
6. Version 0.3.0: the version bump pull request. This session cannot push
   tags or create releases, so the tag, the release files and the Play
   bundle run are left for the maintainer.

The two open items the 0.2.0 efficiency review found are already fixed and
merged in 0.2.0: Find previous (#19) and the system light or dark switch
(#20). This plan's own budgets run measures both again on main, and the
numbers go in "Measured numbers" below. The review's other rows need no
fix, except a larger read chunk for indexing, which it called a small gain
and left for the maintainer; it is not in this plan.

## Desktop changes from 0.2.0 to 0.3.0

Desktop releases after 2026-11-06, from the desktop `CHANGELOG.md` and
`docs/releases/`: 0.5.1 (2026-11-06), 0.6.0 (2026-11-14) and 0.6.1
(2026-11-15), and on 2026-11-18 build provenance attestations for the
release files. 0.5.0 (2026-11-05) came before; its themes, settings panel
and zoom match what Android 0.2.0 took from LeanMark 0.6.0, and its faster
sort (many runs merged at once, the reverse map written in sequence) was
already how the Android sort engine works.

| Desktop | Change | On Android |
| --- | --- | --- |
| 0.6.0 | Hide column from the header's right-click menu; Show all columns | Ported: long press on a column title (which keeps the sort orders) gains Hide column and Show all columns |
| 0.6.0 | More menu: Hide column submenu of the shown columns, Show all columns | Ported: More > Hide column… opens a list of the shown columns; More > Show all columns |
| 0.6.0 | The file is not changed; nothing is saved; a reload, another file or another sheet shows every column | Ported |
| 0.6.0 | Hidden columns are left out of `Ctrl+C` copies | Ported with Copy row in the cell dialog (step 2), which leaves hidden columns out |
| 0.6.0 | Hidden columns are left out of sideways scrolling | Ported: the table pans over the shown columns only |
| 0.6.0 | The last shown column cannot be hidden, so one-column Preview views have nothing to hide | Ported |
| 0.6.0 | A sorted column that is hidden keeps its order; the status marks it as hidden | Ported |
| 0.6.0 | Find still searches whole rows and the status says so while a result is shown | Ported |
| 0.6.0 | CSV, TSV and `.xlsx` sheets; sheet columns keep their letters | Ported |
| 0.6.0 | Rows on screen skip decoding hidden fields | Partly: hidden cells are not cut to width or drawn. They are still read and decoded with the row, which the desktop skips; the app holds a few hundred rows at a time, and Copy row and Show all columns need them |
| 0.6.0 | Accessible row names leave hidden columns out | Ported: the row's content description leaves them out |
| 0.6.0 | Each tab keeps its own hidden columns | Not needed: one file per window |
| 0.5.1 | A zoom step changes only the rows and their titles and paints once | Ported: rows are rebound in place in one layout pass; measured with `dumpsys gfxinfo` |
| 0.5.1 | Ctrl+wheel notches already queued are one zoom change | Not needed: zoom is a button in the settings sheet, one step per tap |
| 0.5.1 | Column widths do not drift when zooming in and out; a width set by hand becomes the basis | Ported for drift. Widths cannot be set by hand on Android |
| 0.5.1 | A file opened while zoomed gets columns sized for that zoom | Already so since 0.2.0; a test now checks it |
| 0.5.1 | Thin scroll bars in the theme's colours | Skipped: the app has RecyclerView's thin fast scroller; recolouring it per theme needs RecyclerView internals. Listed as a known gap |
| 0.5.1 | The settings shortcut list wraps | Not needed: no shortcut list on a phone |
| 0.6.1 | The Microsoft Store lists the app as LeanRows CSV Viewer | Not ported: the Android app name, package id and launcher label stay as they are; the maintainer changes the Play listing |
| 2026-11-18 | Build provenance attestation for release files | Ported to `release.yml` (step 5) |

## 0.2.0 plan and desktop features (done)

The 0.2.0 plan was: an efficiency review, column sorting from desktop
0.4.0, LeanMark 0.6.0's five themes with a settings sheet, and the release.
All of it is merged; the details are under "Done" below.

Desktop 0.4.0 features in 0.2.0:

| Desktop 0.4.0 feature | On Android |
| --- | --- |
| Click a column header to sort the whole file ascending, click again to reverse | Ported: tap a column title |
| Right-click a header for text or numeric order; the same commands in the overflow menu | Ported: long-press a column title, and the More menu |
| Click the Row header, or Restore source order, to go back | Ported: tap Row, or More > Restore source order |
| Cancel sort keeps the view you had | Ported: Cancel next to the progress, and in More |
| Text order by bytes, case sensitive; exact numeric order (integers, decimals, exponents); numbers, then text, then empty values in both directions; ties keep the file's order | Ported with the desktop's test cases |
| Row numbers, Find and Go to row keep the original numbers | Ported |
| 16 MiB sort memory, temporary files in the app's data folder, removed when done and after a crash | Ported: 8 MiB, files in the app's cache, unlinked as soon as they are open so nothing is left behind |
| A sort that will not fit on the drive or in the 8 GiB limit is refused before it starts | Ported: checked against the free space of the app's cache |
| Sorting a .xlsx workbook says it does not work yet | Ported (the app could sort the sheet's CSV copy, but keeps the desktop rule) |
| One sort at a time across tabs | Skipped: the app has one file open at a time |
| Sort commands in the overflow menu and keyboard access | The More menu has them; no keyboard shortcuts on a phone |

Skipped from earlier desktop releases, and why: tabs and several open
files (0.2.0; Android shows one file per window, and the system's recent
apps list already switches between files), keyboard shortcuts (no
keyboard on most phones), the installer and Explorer registration
(Android uses the open-with filters in the manifest).

## Efficiency review

Measured on release builds by the budgets job (API 34 emulator, no GPU),
CI run 41982387830 (PR #14) unless a row says otherwise; "main" is the 0.1.2
code with only the new log lines.

| Place | What it costs | Measured (main) | Proposed fix |
| --- | --- | --- | --- |
| Find previous (`Finder.last`) | Steps back one checkpoint section (about 32 rows) at a time, reads a whole 64 KiB chunk and allocates 576 KiB for each, and when it wraps it searches the whole file again | 2,654 and 3,036 ms with no match in large-multiline.csv, against 364 and 399 ms for Find next; on the JVM it read 408 MB of the 9.6 MB file | Fixed in #19: steps back at least 1 MiB at a time, reuses the buffers, searches only the rest of the file when wrapping. 2,224 to 190 ms (run 41987717205) |
| System light or dark switch (manifest `configChanges` lacks `uiMode`) | The activity is recreated: the file is opened and indexed again and the list goes back to row 1 (an .xlsx sheet is written out again) | 424 and 566 ms until the rows are drawn again, and the place in the file is lost | Fixed with the five themes (#20): `uiMode` is handled and the colours change in place; an emulator test checks the same activity keeps the file and the place |
| APK: Kotlin metadata (`kotlin/*.kotlin_builtins`) and `DebugProbesKt.bin` | Files only kotlin-reflect and coroutine debugging read; the app uses neither | 9 entries, 12,835 bytes stored | Fixed in #15: excluded when packaging. APK 217,221 to 203,088 bytes (run 41986249081) |
| APK: `resources.arsc` | androidx.core brings strings in many languages; the app is in English | 28,420 bytes | Fixed in #16: English resources only. APK 217,221 to 200,241 bytes (run 41984977500) |
| Scrolling | A content description string per bound row and one ellipsized string per cell | 4,490 to 4,600 objects allocated over 10 swipes through 100,001 rows in one run, 5 in another, so the count is not reliable yet | None: small, and needed for TalkBack |
| Rotation | No recreate (`configChanges` covers it); one layout pass | 3 frames; PSS 26.7 MB after, 25.2 MB before | None |
| Open | Cold start to first frame and to rows | first frame 51 ms over the empty app, rows drawn 354 to 378 ms over it | None: under the 1 s budget |
| Indexing (`Table.scan`) | Reads 64 KiB at a time | 178 to 201 ms for 100,001 rows | None now; a larger chunk is a small gain, left for the maintainer |
| Row reads (`Table.rows`) | Allocates a 64 KiB and a 4 KiB buffer per 128-row window | part of the 4,600 objects above | None: small |
| Dead code | `Format.label` and `Format.delimited` are unused | R8 removes them from the APK | Left as is; no size cost |
| Dependencies | Only androidx.recyclerview, which brings androidx.core, collection and customview; R8 keeps only what is used | classes.dex 159,879 bytes stored | None |

Zoom did not exist before 0.2.0; it is measured with the settings sheet.

## Done

0.4.0 so far:

- The plan above (#39).
- Budgets (#40): `scripts/measure.sh` opens large-multiline.csv,
  shuffled-1000000.csv and giant-record.csv in 7 alternating rounds,
  main then the branch, and reports the median and the range of the open
  time, the indexing time, the PSS and the frames over 10 swipes. In its
  own run, with the same app code on both sides, the medians differed by
  up to 8% (run 49531694107, numbers below).
- Interface text in string resources (#41): every word the app shows comes
  from `strings.xml` through one lookup, with the English text unchanged,
  so the language step can relabel the open screen. The .xlsx reader's
  messages and the sort limits stay in English in the code for now, as the
  desktop writes its reader messages in English. The APK grew by 8,448
  bytes, the new string resources (run 49541729034, numbers below).
- The app's version in the settings sheet (#43): the sheet ends with
  "LeanRows" and the installed `versionName`, read from the package
  manager, as the desktop's settings show it. No update check. Nothing
  runs at start for it; the APK grew by 268 bytes (run 49545065594,
  numbers below).
- A byte order mark at byte 0 is not data (#42), as in desktop 0.8.0: the
  table's scan, row reads, the sort's key reader and Find start after a
  UTF-8 mark, so it no longer shows in the first cell and a quote right
  after it opens the first field. Part of a mark, or a mark later in the
  file, stays data. The file's first three bytes are read once, and the
  per-byte loops are the same as before. With the check inside the record
  scanner, Find next with no match was 15 to 25% slower in three CI runs
  (49539286192, 49549737027, 49554532100), and in the first run, with the
  check inside the per-byte loop, indexing took 201 ms against 116 ms.
- Separators (#44), as in desktop 0.8.0: a `.csv` file separated by
  semicolons, tabs or pipes opens in columns. The first 64 KiB decide, with
  the desktop's rules from `separator.rs`: a `sep=` first line, then the
  separator that splits the first 256 records most consistently, with the
  desktop's tie rules; the comma stays when nothing decides. TSV keeps the
  tab. The status line names a separator that is not the comma, and whether
  it was detected or came from the `sep=` line. `Format` carries the
  separator, so the scanner, Find, Copy row and sorting use it unchanged.
- More > Separator (#45), as in desktop 0.8.0: comma, semicolon, tab or
  pipe for an open CSV or TSV file, with the one in use checked. The file
  is read again in place with that separator, from the source already
  open, and is not changed; the status line says "(chosen)". Text lines
  and sheets have no separator, so the item is greyed for them. Turning
  the phone keeps the choice.
- Windows-1252 text (#46), as in desktop 0.8.0: the first 64 KiB of a
  file choose UTF-8 or Windows-1252 with the desktop's rules, and a file
  that is not UTF-8 shows its accented letters, euro signs and curly
  quotes. Cells, Copy, Copy row, Find and text sort use the decoded text;
  the five bytes Windows-1252 does not define stay `\xNN`. Find says so
  when a character of the query has no Windows-1252 byte. The status line
  names the encoding when it is not UTF-8.
- More > Encoding (#47), as in desktop 0.8.0: UTF-8 or Windows-1252 for
  an open text file, with the one in use checked. The file is read again
  in place in that encoding and is not changed; the status line says
  "(chosen)". Excel sheets are not text files, so the item is greyed for
  them. A chosen separator and a chosen encoding keep each other, and
  turning the phone keeps both.
- The budgets job flips the order of the builds every round (#48): main
  was always timed before the branch, and #45, #46 and #47, which changed
  nothing on the way to the first rows, read 11% to 20% slower on rows
  drawn. `scripts/measure.sh` now times them in the given order in odd
  rounds and reversed in even rounds: 18 cold starts per build in six
  rounds, the large files in eight rounds and Find in four, with each
  build's median when timed first and second. `scripts/test-measure.sh`
  checks the order with a stand-in adb, and CI runs it.
- Sorting `.xlsx` sheets (#49), as in desktop 0.8.0: a tapped column
  title sorts a sheet as it sorts a CSV file, with Restore and Cancel.
  Text order compares the text the sheet shows. Numeric order uses the
  desktop's keys, as the owner chose: numbers by their stored value, dates
  and times by their stored serial, then booleans, errors and text, and
  empty cells last, compared with the phone's CSV numeric order. A numeric
  sort reads the sheet once more for the stored values, into a temporary
  file in the sort folder.
- Simplified Chinese and Japanese (#50), as in desktop 0.7.0, with the
  desktop's strings at its `v0.8.0` tag. `tools/l10n/generate.py` writes
  `values-zh-rCN` and `values-ja` from the desktop's tables; no
  translation was written for the phone, and the 47 strings that only the
  phone has stay in English. The settings sheet has Language: System,
  English, 简体中文, 日本語, saved next to the theme under the desktop's
  names. System follows the phone's first language by the desktop's rule,
  and `zh-SG` and `zh-Hans` get the Chinese table. Settings saved by 0.3.0
  have no language and follow the phone. A choice applies at once and
  keeps the file, the place, the sort and the hidden columns. At 320 dp the
  toolbar buttons that do not fit move into the More menu, and Match case
  moves to a second row. The bundle keeps the three languages in the base
  APK. A CI job runs the System tests on emulators set to zh-CN, ja-JP and
  zh-SG.
- Version 0.4.0 (#51): version code 6, the changelog entry, the release
  notes in `docs/releases/v0.4.0.md`, the Play "What's new" text, the
  README and the phone test.
- The Play description for 0.4.0 (#52), in English only: sorting Excel
  sheets, the separators, Windows-1252 text and the three interface
  languages, and the text limit is UTF-8 or Windows-1252. The maintainer
  copies it to the Play listing.
- The toolbar title shortens a long file name in the middle again (#54).
  #50 put a text watcher on the title so the buttons give way again when
  it changes. A watcher makes a TextView's text editable, and Android does
  not shorten an editable single line in the middle, so from #50 on a long
  name was cut at the side: `weather-stations.c` at full width on the
  store screenshots of #53. The toolbar now sets the title and asks for
  the layout itself. The 320 dp checks did not see it because they let a
  file name in the title pass unchecked; now a name wider than its room
  must carry the ellipsis in the middle.
- The release notes measure the 0.4.0 code against 0.3.0 again (#55):
  run 49682669236 on the merge of #54, and Find with no match timed 12 or
  16 times per build on one emulator in five runs, the last two with the
  search thread's own CPU and wait times. Find reads the file as in 0.3.0;
  the extra time is time the search waits while other work runs (see
  Measured numbers).
- The commit for the tag (#56): the merge of #55, d2b3e58, in Releasing
  0.4.0, and #55's own budgets run as a second check of two builds of the
  same app code.
- A find bar button shows its press when it is touched (#57). Since #50
  the find bar is a ViewGroup of its own, and a ViewGroup holds back a
  child's press for 100 ms in case the touch turns into a scroll. On a
  quick tap the press was drawn only after the tap had started the
  search, so each Find with no match drew one frame more than in 0.3.0
  (run 49705814157). With the press shown at once, the tapped button and
  the window draw as often as in 0.3.0 (run 49710073391, see Measured
  numbers). An emulator test touches each find bar button, in one row and
  in two, and checks that it is pressed at once. This changes the app
  code after the merge of #55, so the release notes are measured again
  and the commit for the tag moves (see Releasing 0.4.0).
- The release notes measure 0.4.0 against 0.3.0 on #57's code (#58): the
  budgets job on #57's branch head against `v0.3.0` (run 49715935237; the
  merge of #57 has the same tree), and Find with no match in 16 rounds on
  release builds of 0.3.0, 0.4.0 before #57 and #57 (run 49719264276).
  Find next took 4.5% longer than in 0.3.0 over the 16 rounds (0.4.0
  before #57: 8.0%) and 17.6% over the 4 rounds of the budgets job; the
  cause was not found.
- The commit for the tag (#59): the merge of #58, c61d983, in Releasing
  0.4.0, and #58's own budgets run as a second check of two builds of the
  same app code.
- The README, the site and the screenshots for 0.4.0 (#53), merged after
  the release. The dark screenshot now shows `inline-semicolon.csv` from
  the desktop's tests in columns, with "Separator: semicolon (detected)" in
  the status line; the light one still shows `weather-stations.csv` and is
  the same image as for 0.3.0. `scripts/screenshots.sh` reads the status
  line after each capture and stops if it does not show what the capture
  is for.

0.3.0, released 2026-11-18 (tag v0.3.0, GitHub release with the APK, the
bundle and their `.sha256` files); after it, the Play description (#37)
and the README, site and screenshots (#38):

- The plan above (#29). Its budgets run (44312402286, main against the
  same code) measured the two items the 0.2.0 review found again: Find
  previous with no match in 100,001 rows 160 and 178 ms (2,654 ms in
  0.1.2), Find next 358 and 359 ms, and a system switch to dark 46 ms until
  the rows are drawn again, with the file kept (424 ms and a reopened file
  in 0.1.2). Both stay fixed.
- The budgets job also runs when CI is started by hand on a branch, against
  main (#30), so a pull request can be opened with its numbers. Its first
  budgets attempt lost the emulator right after boot; the rerun passed.
- Copy row (#31): the cell dialog has Copy row, which copies the row number
  and every cell, separated by tabs, as desktop `Ctrl+C` copies a row.
- Build provenance attestations (#33): `release.yml` gives the release job
  `id-token: write` and `attestations: write` and runs
  `actions/attest-build-provenance` v4.2.2, pinned to commit
  4d101475d8b20a2381f78447822ac1eab6504dd8, on the APKs and the bundle
  after the signer check and before the files are attached. The README
  says how to check a download with `gh attestation verify`. It runs for
  the first time with the 0.3.0 release files.
- A manual CI run can measure against any branch, tag or commit (#35), so
  the version bump compares 0.3.0 with the v0.2.0 tag on one emulator.
  Checked with base v0.2.0 in run 44337327373.
- Zoom from desktop 0.5.1 (#34). Each column keeps the width it was sized
  at and every zoomed width is worked out from it; before, each step
  multiplied the last widths, which drifted by about 0.0001 px per trip
  through all the levels. A zoom step binds the row views on screen again
  in one layout pass instead of dropping them and making new ones. The
  budgets job measured no difference in time or frames (13 zoom changes:
  median 16 and 15 ms until the next frame, 89 frames on both, run
  44334941454); on this emulator a step was already one frame.
- Hide columns from desktop 0.6.0 (#32). A long press on a column title
  keeps the four sort orders and Restore source order, and gains Hide
  column and Show all columns, as the desktop's header menu has them. The
  More menu gains Hide column…, a list of the shown columns, and Show all
  columns. Hidden columns are left out of drawing, taps, sideways panning,
  row descriptions and Copy row; the last shown column cannot be hidden; a
  sorted column stays sorted and the status line marks it "(hidden)"; Find
  searches whole rows and says so. Nothing is saved.

0.2.0:

- 0.2.0 work so far: the budgets job also measures Find, a system theme
  switch, rotation and allocations (#14); Kotlin metadata left out of the
  APK (#15); English resources only (#16); the sort engine (#17), with the
  desktop's order and test cases, one read of the file and a multi-way
  merge: 10,000,000 rows in 9.7 s (text) and 12.5 s (numbers) on the JVM
  with a 40 MiB heap.
- Find previous reads the file about once (#19): 2,224 to 190 ms with no
  match in 100,001 rows on the emulator.
- Sorting on the screen (#18): tap a title, tap again to reverse, long-press
  for numbers, tap Row for the file's order, More menu, Cancel, a space
  check, no sorting for .xlsx. A million shuffled rows sort in 1,490 ms on
  the emulator (release build, run 41988225938); peak PSS 57,846 KB while
  sorting, 27,262 KB after.
- The five themes of LeanMark 0.6.0, the theme dot and the settings sheet
  with theme and table zoom (#20). A system switch to dark recolours in
  place and keeps the file and the place.
  Theme button 15 ms, zoom step 16 ms, system dark switch 207 to 33 ms
  (run 42051398128).

- Gradle project: Kotlin, classic Views. One library: androidx.recyclerview
  1.4.0 for the table (it brings androidx.core and androidx.collection; the
  release APK is 204 KB). compileSdk and targetSdk 36, minSdk 26.
- Manifest: no permissions (the one androidx.core adds is removed and a test
  checks the merged manifest); open-with filters for CSV, TSV, JSON Lines and
  log files (VIEW and SEND); backup off.
- Table (PR #2): a port of the desktop row engine (record scanner, fields,
  cell text, adaptive row index), checked against the desktop engine's own
  output for 20 inputs. Files are read with pread where the provider gives a
  real file; a pipe is copied to the cache first and removed as soon as it
  is open. Rows are read in 128-row windows around what is on screen, three
  windows kept. Find (with Match case), Go to row, a cell dialog with copy,
  sideways panning with the row numbers fixed, a fast scroller, rotation.
- CI: lint, JVM tests, release APK and bundle, the permission check,
  instrumented tests on API 26 and API 34, budgets against the base branch
  and an empty app, APK contents and the arm64 download size. Mutation check:
  `mutations.yml` with `mutations/*.json`.
- Excel .xlsx (PR #4, v0.1.1): the chosen sheet is written as CSV into the
  cache and shown by the row engine, with columns A, B, C and a Sheet button
  for the other visible sheets. The rules are in `docs/XLSX.md`, shared with
  desktop LeanRows. The zip is read through its central directory and each
  part is counted while it is unpacked; DOCTYPE is refused. Test files come
  from LibreOffice, XlsxWriter and openpyxl, and the expected rows from
  `tools/xlsx-fixtures/oracle.py`, a second implementation.
- Store texts, data safety, content rating, closed-test plan and light and
  dark screenshots in `store/`; signing steps in the README.

- The first frame was about 100 ms later than main after #20. Bisected on
  the budgets job: the settings button's vector icon. #27 draws it in code.
  First frame minus the empty app 99 to 89 ms, rows drawn minus the empty
  app 359 to 267 ms, main against the branch (run 42178980021).

## In progress

- Remembered places and the faster scan (Unreleased in the changelog). The
  text of the settings group is new and in English only: the Chinese and
  Japanese text comes from the desktop's tables at the tag in
  `tools/l10n/desktop-tag.txt`, which is older. The desktop has the same
  text in both languages since this change.
- Releasing 0.4.0. The tag, the GitHub release, "Release files" and "Play
  bundle" are left to the maintainer, because this session could not
  create the tag (see Releasing 0.4.0). The README and site pull request
  (#53) stays open until the release exists.

## Remaining

- Steps 12 and 13 of the 0.4.0 plan: the tag and the release (see
  Releasing 0.4.0), then merging #53. The measurement against `v0.3.0`
  ran on #57's code (run 49715935237, under Measured numbers); the tag
  adds no app code to it.
- Delete the branches this session pushed but could not delete (the
  session's GitHub proxy refuses to delete refs): the merged pull request
  branches, the `ccr-48c57e88-pl43xg-red-*` branches with the failing
  tests, `ccr-48c57e88-pl43xg-mutant-sheet-switch`,
  `ccr-48c57e88-pl43xg-mutant-system-language`, and the Find check
  branches `ccr-48c57e88-pl43xg-bisect-*`. Keep
  `ccr-48c57e88-pl43xg-store-docs-0.4.0` until #53 is merged.
- The phone test below, on real hardware, now with sorting a sheet and the
  languages.
- Strip the footer line the session's GitHub proxy added to the bodies of
  #29 to #36, and of the 0.4.0 pull requests.
- Play Console setup and the closed test (see `store/closed-test.md`);
  these need the maintainer's account.

## Releasing 0.4.0

This session could not create the `v0.4.0` tag. `git push origin v0.4.0`
ended with `error: RPC failed; HTTP 403 curl 22 The requested URL returned
error: 403`, and `POST repos/abooodbah/leanrows-android/git/tags` through
the REST API was refused with HTTP 403 "Write access to this GitHub API
path is not permitted through this proxy." (2026-12-15). So there is no
tag and no release yet, and "Release files" and "Play bundle" have not
run: both need the tag, and creating a release without the tag would make
a lightweight tag on whatever main is then.

From a clone of main on the maintainer's computer, in this order: the tag,
the release, the "Release files" run, the "Play bundle" run, then merging
the README and site pull request (#53). The tag goes on the merge commit
of #58, c61d983b7ab551629ed736b4b98cd53da9218f3f,
which has the final release notes, even if main has moved on since. Its
app code is that of #57's merge, 1f969af, which run 49715935237 measured
against 0.3.0 on #57's branch head, 0ef5afa, the same tree. The merge of
#55, d2b3e58, which this section named before #57, is no longer the
commit for the tag. The message is `docs/releases/v0.4.0.md` with
git's default cleanup, which drops the lines that start with `#`, as for
v0.3.0.

```sh
git fetch origin
git tag -a v0.4.0 -F docs/releases/v0.4.0.md c61d983b7ab551629ed736b4b98cd53da9218f3f
git push origin v0.4.0
gh release create v0.4.0 --verify-tag --title "LeanRows for Android 0.4.0" --notes-file docs/releases/v0.4.0.md
gh workflow run release.yml -f tag=v0.4.0
# When the run has attested and attached the files:
gh release view v0.4.0
gh workflow run play-bundle.yml -f tag=v0.4.0
# When the release has its files: the README and site for 0.4.0.
gh pr merge 53 --merge \
  --subject "Bring the README, site and screenshots up to date with 0.4.0 (#53)" \
  --body "The README and the site describe 0.4.0."
```

v0.3.0 was published at once, not as a draft or a pre-release; the same
goes for v0.4.0. `--verify-tag` stops `gh release create` if the tag is
missing instead of making one.

The "Release files" run builds `LeanRows-0.4.0.apk`, `LeanRows-0.4.0.aab`,
`LeanRows-0.4.0-debug.apk`, `empty-app.apk` and
`LeanRows-0.4.0-phone-test-files.zip`, attests the APKs and the bundle, and
attaches the five files with a `.sha256` for each, ten files as for v0.3.0.
Check a file with
`gh attestation verify LeanRows-0.4.0.apk --repo abooodbah/leanrows-android`.
The "Play bundle" run keeps the bundle signed with the upload key as a
workflow artifact for 7 days; nothing is uploaded to Google Play.

#53 waits for the release because `pages.yml` deploys `site/` from main,
and the README there names 0.4.0 as the latest release and
`LeanRows-0.4.0.apk` in its download check.

## Mutation checks

Remembered places, `mutations/places.json` (workflow run 52721767888): 22
mutations, 21 caught. "The first matching line wins, not the longest" was
not; `PlacesTest.aFileThatGrewKeepsItsPlaceAndAnotherFileHasNone` now also
saves the two lines in the other order.

Device mutations for sorting (workflow run 41988605064), all caught:

| Mutation | File | First failing test | Failing tests |
| --- | --- | --- | ---: |
| file:// URIs are read | `MainActivity.kt` | TableTest.fileUrisAreRefused | 1 |
| Stream copies are left in the cache | `Sources.kt` | TableTest.aStreamWithoutASizeIsCopiedThenShown | 1 |
| Sideways drags are not taken | `TableViews.kt` | TableTest.aSidewaysDragMovesTheColumnsButNotTheRowNumbers | 1 |
| Match case is ignored | `MainActivity.kt` | TableTest.findJumpsToTheNextMatchingRow | 1 |
| The unterminated quote is not reported | `MainActivity.kt` | TableTest.anUnterminatedQuoteIsReported | 1 |
| A second tap does not reverse the sort | `MainActivity.kt` | SortTableTest.tappingATitleSortsTheWholeFileAndTappingAgainReverses | 1 |
| Tapping Row does not restore the file's order | `MainActivity.kt` | SortTableTest.aLongPressOffersNumericOrderAndTappingRowRestoresTheFile | 1 |
| Workbooks are sorted | `MainActivity.kt` | SortTableTest.aWorkbookIsNotSortedAndSaysSo | 1 |
| Sorted rows show their place, not their number | `TableViews.kt` | SortTableTest.aMillionRowsSortInBoundedMemoryAndStaySortedWhenRotated | 4 |
| Find shows the file row's place, not the sorted one | `MainActivity.kt` | SortTableTest.findAndGoToRowUseTheFilesOwnNumbersInASortedView | 1 |
| Go to row ignores the sort | `MainActivity.kt` | SortTableTest.findAndGoToRowUseTheFilesOwnNumbersInASortedView | 1 |
| No space check before a sort | `MainActivity.kt` | SortTableTest.aSortThatWouldNotFitIsRefusedBeforeItStarts | 1 |
| The long-press menu sorts as text | `MainActivity.kt` | SortTableTest.aLongPressOffersNumericOrderAndTappingRowRestoresTheFile | 1 |

Theme mutations: all caught (run 41989890809, see #20).

0.3.0 mutations, all caught: Copy row (#31, run 44316875150), hiding
columns (#32, device run 44323386381; JVM run locally after Maven Central
refused the CI job with HTTP 429), zoom (#34, run 44334946599), and the
release workflow check (#33, by hand). The tables are in the pull requests.

0.4.0 mutations, all caught: interface text (#41, run 49531719352), the
byte order mark (#42, JVM, run locally), the version (#43, run
49537932709), separators (#44, run 49591773023), More > Separator (#45,
run 49596562603), Windows-1252 (#46, run 49606308783), More > Encoding
(#47, run 49610388615), the budgets order (#48, run 49621287707), `.xlsx`
sorting (#49, run 49621374414), the languages (#50, run 49625848636)
the title (#54, run 49677471504) and the find bar's press (#57, run
49715780283).
"System ignores the phone's language" is caught only by the phone-language
job, so it ran by hand on a scratch branch (run 49621744981): all three
phones failed `LanguageTest.settingsFromBeforeTheLanguageChoiceFollowThePhone`.
The tables are in the pull requests.

## Known gaps

- The APK carries no licence notices for AndroidX (Apache 2.0). Desktop
  0.9.0 added `THIRD_PARTY_NOTICES.md` for its Rust crates; whether the
  Android app should show or ship notices is left to the maintainer.
- The fast scroller is drawn in one grey for light and one for dark system
  mode, not in the app theme's colours (desktop 0.5.1 themes its scroll
  bars). RecyclerView creates its fast scroller from XML and keeps its
  drawables private.
- Hidden columns are still read and decoded with their row; only cutting
  them to width and drawing them is skipped.
- A hide or show message stays under the status line until the next sort,
  Find, or hide or show.
- `store/full-description.txt` still has the 0.2.0 text; the Play
  description is `fastlane/metadata/android/en-US/full_description.txt`,
  and the maintainer edits the Play listing.
- The README says the bundle on a GitHub release is signed with CI's
  throwaway key, but `release.yml` signs it with the release key.

- .xls, .xlsm and .xlsb are not supported. Number formats other than dates
  and times are not applied, so 12.5% shows as 0.125.
- No test workbook was written by Excel itself, and none has phonetic text
  (used with Japanese), because none of the writers used makes it.
- A sheet is written out in full before it is shown: about 3 s for 100,000
  rows on the emulator.
- Columns are named Column 1, Column 2 and so on, and the first line is
  shown as a row, as in the desktop app; there is no header detection.
- At most 64 fields of 1,024 bytes are shown per record, from its first
  4 KiB, as in the desktop app; longer cells end with " ...".
- Release builds from CI are signed with a throwaway key that changes with
  every run, so one release cannot be installed over another; uninstall
  first.
- The emulator has no GPU, so start time and jank from CI are not the
  budget check.
- A number with an exponent past about 9.2e18, such as 1e99999999999999999999,
  makes a numeric sort stop with a message, as on the desktop.
- Peak PSS while sorting a million rows is about 32 MB over the file's own
  (the runtime grows its heap for the 8 MiB of sort buffers); it falls back
  after the sort. Not yet measured for ten million rows on a phone.
- A file that changes while it is sorted is not detected (the desktop
  checks its size and time); the app reads one open copy of it.
- The allocation count over the swipes in the budgets job is not reliable
  yet (4,600 objects in some runs, 5 in others).
- `CopyRowTest.aRowFarDownAHundredThousandRowsIsCopiedAfterScrollingAndRotating`
  sometimes times out on the API 34 emulator waiting for row 100,001 to
  reach the screen (#39); a rerun of the job passed.
- CI jobs sometimes fail before building because Maven Central answers
  HTTP 429; a rerun of the failed job is enough (#41).
- A semicolon or pipe file that arrives with no name and no CSV content
  type is still sniffed for commas and tabs only, and opens as text lines
  (#44). The desktop always has a file name.
- `SeparatorTableTest.aLargeSemicolonFileScrollsToItsLastRowAndKeepsItsColumnsWhenRotated`
  timed out once on the API 34 emulator waiting for row 200,001 (run
  49614280650), as `CopyRowTest` does sometimes, and
  `ChooseEncodingTest.aLargeFileIsReadAgainInTheChosenEncodingAndKeepsItWhenRotated`
  failed once in a mutation run with a mutation it does not reach (run
  49621374414).
- An `.xlsx` sort compares whole cells, as the phone's CSV sort does; the
  desktop cuts its keys at 1 KiB per cell (#49). The time to sort a sheet
  is not in the budgets job.
- 47 strings that only the phone has are English in the Chinese and
  Japanese interface, among them a few status words and what TalkBack
  reads for a row and a cell (#50). The pull request lists them.
- System looks at the phone's first language only, as the desktop looks at
  one system language. Han characters are drawn in the forms of the
  phone's locale, not of the chosen language.
- The result of the last Find in the status line gives way to the plain
  status when the language changes.
- Find with no match still takes longer than in 0.3.0 on the emulator
  after #57: Find next 4.5% and Find previous 5.4% over 16 rounds of
  release builds (run 49719264276), and Find next 17.6% over the 4 rounds
  of the budgets job (run 49715935237). The search loop is the same, and
  the search thread's CPU time was within 0% to 9% of 0.3.0's. #57
  removed the extra frame the tapped find bar button drew; the cause of
  the rest was not found.
- Record ends reach their callers through a Kotlin function type, which
  boxes both offsets, so Find, the scan, row reads and the sort allocate
  for every record, as in 0.3.0. One Find with no match in
  large-multiline.csv allocated about 6.0 MB on the JVM.
- `ChooseSeparatorTest.aLargeFileIsReadAgainWithTheChosenSeparatorAndKeepsItWhenRotated`
  timed out once on the API 34 emulator waiting for row 200,001 (#54, run
  49677530263, attempt 1); the rerun passed.

## Measured numbers

Remembered places and the faster scan against `main` (f96442d, the app code
of 0.4.0), budgets job, every build with a full store of 1,000 places (run
52728383500). "Same code" is the branch against itself (run 52728386590).
Median and range:

| Measure | main | Branch | Same code |
| --- | ---: | ---: | ---: |
| Release APK, all ABIs (bytes) | 249,712 | 259,620 | |
| Cold start to first frame, weather-stations.csv (ms, 18) | 801.5 (688 to 881) | 802 (655 to 888) | 696, 695 |
| Cold start to rows drawn, weather-stations.csv (ms, 18) | 1,026.5 (910 to 1,106) | 834 (721 to 926) | 709, 715.5 |
| large-multiline.csv drawn (ms, 8) | 1,062.5 (933 to 1,170) | 863 (814 to 888) | 710, 704.5 |
| shuffled-1000000.csv drawn (ms, 8) | 1,077.5 (980 to 1,153) | 830.5 (799 to 926) | 740.5, 688.5 |
| giant-record.csv drawn (ms, 8) | 1,402.5 (1,346 to 1,483) | 1,106.5 (1,037 to 1,218) | 909, 931 |
| Looking for the place, shuffled-1000000.csv (ms, 8) | | 29.8 (10.3 to 53.0) | |
| Indexing large-multiline.csv (ms, 8) | 150.5 (121 to 197) | 62.5 (42 to 118) | 48.5, 57.5 |
| Indexing shuffled-1000000.csv (ms, 8) | 390.5 (325 to 438) | 140.5 (92 to 192) | 98, 113 |
| PSS after large-multiline.csv (KB, 8) | 26,268.5 | 23,147 | 23,182.5, 23,271 |
| PSS after shuffled-1000000.csv (KB, 8) | 53,914.5 | 22,720.5 | 22,873.5, 22,852 |
| PSS after giant-record.csv (KB, 8) | 21,766 | 21,989 | 22,133, 22,142 |
| Sorting 1,000,001 rows by the first column (ms, one sort) | 886 | 915 | 757, 726 |

The scan keeps fewer objects: each row's start and end used to be two boxed
numbers. That is where the memory went.

0.4.0 against 0.3.0 for the tag: #57's branch head (0ef5afa, the same
tree as the merge of #57, 1f969af, and the app code of the tag) against
the `v0.3.0` tag, budgets job on the API 34 emulator in the flipped order
(run 49715935237). The APK grows by 31,060 bytes (14.2%). The bundle
grows from 480,708 to 519,479 bytes and what Play sends an arm64 phone
from 411,378 to 457,394 bytes (the build job of the same run, and #36's
run 44387335223 for 0.3.0):

| Measure | 0.3.0 | 0.4.0 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 218,724 | 249,784 |
| Cold start to first frame, weather-stations.csv (ms, median of 18) | 667.5 (609 to 764) | 682.5 (620 to 764) |
| The same, minus an empty app's first frame (ms) | 135 | 150 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 891.5 (814 to 1,033) | 874 (764 to 966) |
| The same, minus an empty app's first frame (ms) | 359 | 342 |
| PSS after weather-stations.csv (KB) | 22,852 | 23,309 |
| large-multiline.csv drawn (ms, median of 8) | 944 (771 to 1,034) | 896 (813 to 996) |
| Indexing large-multiline.csv (ms, median of 8) | 161.5 | 134 |
| PSS after large-multiline.csv (KB, median of 8) | 25,860.5 | 26,147.5 |
| shuffled-1000000.csv drawn (ms, median of 8) | 940 | 997.5 |
| Indexing shuffled-1000000.csv (ms, median of 8) | 313.5 | 319.5 |
| PSS after shuffled-1000000.csv (KB, median of 8) | 53,755 | 53,936 |
| giant-record.csv drawn (ms, median of 8) | 1,322 | 1,254 |
| Janky frames over 10 swipes, share (software GPU) | 63.63% | 64.44% |
| 90th percentile frame time over 10 swipes (ms) | 73 | 73 |
| Find next, no match, large-multiline.csv (ms, median of 4) | 284.5 (281 to 294) | 334.5 (295 to 348) |
| Find previous, no match, large-multiline.csv (ms, median of 4) | 148 (123 to 154) | 150.5 (135 to 174) |
| System switch to dark until rows are drawn again (ms) | 49 | 59 |
| Sort 1,000,001 rows, text (ms) | 826 | 828 |
| Peak PSS while sorting (KB) | 61,680 | 62,760 |
| large-weather.xlsx rows drawn (ms, median of 3) | 3,023 | 3,037 |

More than 10% worse: Find next (17.6%; see the Find check below), the
first frame minus the empty app, 135 to 150 ms (11.1%), and the switch to
dark, 49 to 59 ms. The first frame is 15 ms later on a cold start of
667.5 ms, with ranges of 609 to 764 and 620 to 764 ms; run 49682669236
read 13 ms, and the rows are drawn 17 ms sooner. What 0.4.0 does in those
15 ms was not traced. The switch to dark is one sample per build; run
49682669236 read 51 and 36 ms.

0.4.0 against 0.3.0 before #57: main at the merge of #54 (b4aaef7, the
app code before #57) against the `v0.3.0` tag, budgets job on the API 34
emulator in the flipped order (run 49682669236). The APK grows by 31,108
bytes (14.2%); #54 took 120 bytes off. The bundle grows from 480,708 to
519,489 bytes and what Play sends an arm64 phone from 411,378 to 457,406
bytes (the build job of the same run, and #36's run 44387335223 for
0.3.0). The first frame minus the empty app reads 13 ms (9.7%) later, and
the rows drawn minus the empty app 21 ms earlier:

| Measure | 0.3.0 | 0.4.0 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 218,724 | 249,832 |
| Cold start to first frame, weather-stations.csv (ms, median of 18) | 686 (591 to 783) | 699.5 (628 to 776) |
| The same, minus an empty app's first frame (ms) | 134 | 147 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 910.5 (796 to 1,026) | 889 (808 to 961) |
| The same, minus an empty app's first frame (ms) | 358 | 337 |
| PSS after weather-stations.csv (KB) | 22,949 | 23,080 |
| large-multiline.csv drawn (ms, median of 8) | 984.5 (845 to 1,162) | 954.5 (869 to 1,031) |
| Indexing large-multiline.csv (ms, median of 8) | 112 | 121 |
| PSS after large-multiline.csv (KB, median of 8) | 26,159 | 26,247.5 |
| shuffled-1000000.csv drawn (ms, median of 8) | 988 | 1,002.5 |
| Indexing shuffled-1000000.csv (ms, median of 8) | 338 | 325 |
| PSS after shuffled-1000000.csv (KB, median of 8) | 53,749 | 54,625 |
| giant-record.csv drawn (ms, median of 8) | 1,290.5 | 1,307.5 |
| Janky frames over 10 swipes, share (software GPU) | 66.22% | 65.03% |
| 90th percentile frame time over 10 swipes (ms) | 73 | 73 |
| Find next, no match, large-multiline.csv (ms, median of 4) | 278.5 (246 to 345) | 316 (285 to 334) |
| Find previous, no match, large-multiline.csv (ms, median of 4) | 112.5 (93 to 121) | 106.5 (103 to 167) |
| System switch to dark until rows are drawn again (ms) | 51 | 36 |
| Sort 1,000,001 rows, text (ms) | 822 | 756 |
| Peak PSS while sorting (KB) | 61,687 | 63,249 |
| large-weather.xlsx rows drawn (ms, median of 3) | 3,064 | 2,989 |

The Find check. #51's run read Find with no match slower than 0.3.0 in
both attempts, so Find was timed again on scratch branches
(`ccr-48c57e88-pl43xg-bisect-*`, budgets-only workflows, not merged).
First each merge against the merge before it, 8 rounds each: #42 against
`v0.3.0` (run 49671788525), #44 (49671792565), #46 (49671796637), #47
(49671800568), #49 (49671804528) and #50 (49671808135). Only #50 read
more than 10% slower: Find previous 145.5 to 180.5 ms. Find next moved by
10% or less at every merge. #50 changed no search code. Then the builds
on one emulator, taking turns, 12 or 16 rounds each:

| Run | Rounds | Find next, 0.3.0 / 0.4.0 (ms) | Find previous, 0.3.0 / 0.4.0 (ms) |
| --- | ---: | ---: | ---: |
| 49675749306 (0.4.0: #54's branch) | 12 | 343.5 / 375.5 | 214 / 219 |
| 49682679896 | 16 | 349 / 348 | 148 / 167 |
| 49686472652 | 16 | 457 / 512.5 | 221.5 / 245.5 |
| 49686573024 | 16 | 401 / 452 | 206 / 233 |
| 49691889308 | 16 | 285.5 / 312 | 169 / 164.5 |

The build before #50 (9c921ce) read 355 / 199.5 ms in 49675749306 and
424 / 206 ms in 49686573024, and #50's merge 367 / 214.5 ms in
49675749306: Find next grows a little at each step, and Find previous
moved with #50 in some runs and not in others.

The last two runs log the search thread itself. Its CPU time
(`SystemClock.currentThreadTimeMillis`) in 49686573024 was 289 / 305 ms
for Find next and 143.5 / 156 ms for Find previous (+5.5% and +8.7%), and
its run time from `/proc/self/task/*/schedstat` in 49691889308 was 170.5 /
173 ms and 93 / 93 ms. It waited about 1 ms in the queue before the search
started. The rest of the wall time is time the search thread was not
running: waiting for a CPU (14 / 24 ms in the first Find next of
49691889308), and time the emulator counts as neither running nor waiting,
which follows the emulator's steal time in `/proc/stat` (correlation 0.25
to 0.51 per round, the three builds pooled) more than the app's
RenderThread (-0.08 to 0.31). The emulator has 4 virtual CPUs on a 4-CPU
runner and renders in software. During a search the RenderThread ran 5 to
13 ms longer in the 0.4.0 builds than in 0.3.0 in three of four cases
(first and second Find next and previous, medians 16 to 58 ms in 0.3.0);
what it drew is traced below. Find previous ran a garbage
collection in 15 or 16 of 16 rounds in every build (`art.gc.gc-count`),
the first Find next in 0 to 2 of 16.

49691889308 also ran a third build: 0.4.0 with Find keeping one set of
read buffers for all its searches (`tools/findstat/held.py` on the scratch
branch). It read 312.5 / 181.5 ms for the first Find next and previous,
against 312 / 164.5 ms for 0.4.0: as far from 0.4.0 as 0.4.0 is from
0.3.0. Per round, 0.4.0 was slower than 0.3.0 in 11, 7, 8 and 10 of 16
rounds (first next, first previous, second next, second previous), and the
buffers build slower than 0.4.0 in 9, 10, 10 and 8. A second search in the
same process read 126.5 / 145.5 ms for next and 147.5 / 151.5 ms for
previous. #55's own budgets run (49698205484) compared two builds of the
same app code, main and the branch: Find next 345 / 371.5 ms and Find
previous 212.5 / 186.5 ms, median of 4. So the search does the same work
as in 0.3.0; the extra time is time it waits while other work runs on the
emulator, and it changes from run to run.

One Find with no match in large-multiline.csv (9,587,216 bytes)
allocated about 6.0 MB on the JVM, in every search, measured with
`ThreadMXBean` in a unit test run here and not committed: every record
end boxes two `Long` values on its way through the `(Long, Long) ->
Boolean` callback, and each search makes two sets of read buffers of
576 KiB. The callback is the same in 0.3.0. Keeping the buffers alone did
not change the times above.

What the RenderThread drew was traced next on the same scratch branch:
each view on the main screen counted its text changes, layout passes and
draws (`tools/diag/diag.py`), and `dumpsys gfxinfo` was reset before each
Find and read after it. In run 49705814157 (0.3.0 against 0.4.0, 16
rounds) no view was measured or laid out during a search in either build,
and the status line changed its text once in both. The tapped button drew
once more in 0.4.0, and so did the window. 0.4.0's find bar is a ViewGroup
of its own (#50), which holds back a touched child's press; 0.3.0's was a
LinearLayout, which does not. Run 49710073391 (attempt 2; in attempt 1
the emulator went offline before the first round) added 0.4.0 with the
press shown at once, as #57 does. Medians of 16, range in brackets:

| Find with no match | 0.3.0 | 0.4.0 | 0.4.0 with #57 |
| --- | ---: | ---: | ---: |
| Find next: draws of the button | 2.5 (2 to 3) | 4 (3 to 4) | 3 (2 to 3) |
| Find next: frames during the search | 3 (2 to 4) | 5 (3 to 5) | 3 (2 to 3) |
| Find next (ms) | 282 | 295 | 278 |
| Find previous: draws of the button | 2 (2 to 2) | 3 (3 to 3) | 2 (2 to 2) |
| Find previous: frames during the search | 2 (2 to 3) | 3.5 (3 to 4) | 2.5 (2 to 3) |
| Find previous (ms) | 137.5 | 160.5 | 140 |

Per round, 0.4.0 was slower than 0.3.0 in 10 and 11 of 16 rounds (next,
previous), and 0.4.0 with #57 in 8 and 8. These builds count in every
view, so their times are not those of the release builds. The emulator
draws in software, so a frame costs it more CPU time than a phone with a
GPU spends; the extra frame was not measured on a phone.

Run 49719264276 then timed release builds without counters, with main's
`measure.sh`, 16 rounds each: 0.3.0, 0.4.0 before #57 (b4aaef7) and #57's
branch head (0ef5afa). Find next read 331.5 / 358 / 346.5 ms and Find
previous 149.5 / 166 / 157.5 ms. Per round, #57 was slower than 0.3.0 in
8 and 9 of 16 rounds (next, previous) and slower than 0.4.0 before it in
3 and 7. #57's own budgets job (run 49715865743, main against the branch,
4 rounds) read Find next 293.5 / 306.5 ms and Find previous 149 / 121 ms,
and the budgets job against `v0.3.0` (run 49715935237, 4 rounds) 284.5 /
334.5 ms and 148 / 150.5 ms. So with #57 both searches read about 5%
behind 0.3.0 over 16 rounds (Find next 4.5%, Find previous 5.4%), slower
in 8 and 9 of 16 rounds, and Find next 17.6% behind over the 4 rounds of
the budgets job; the cause was not found. #58's own budgets run
(49723055390) compared two builds of #57's app code, main and the branch:
Find next 363 / 425 ms and Find previous 232 / 221 ms, median of 4. Two
builds of the same code read 17% apart on Find next there, as far apart
as 0.3.0 and 0.4.0 in 49715935237.

The same run built the same code to 249,712 bytes on the base side and
249,784 on the branch side, and b4aaef7 read 249,760 and 249,832 the same
way: the budgets job's base build is 72 bytes smaller. Like for like, #57
makes the APK 48 bytes smaller, and the 0.4.0 APK grows by 30,988 bytes
over 0.3.0 rather than 31,060 (14.2% either way).

0.4.0 against 0.3.0 at the version bump: the version bump branch (cfc11ec,
the app code of main at #50) against the `v0.3.0` tag, budgets job on the
API 34 emulator in the flipped order, run twice (run 49642001421, attempts
1 and 2; the second runner was slower on both sides). The APK grows by
31,228 bytes (14%): string resources #41 +8,448, separators and encodings
#44 to #47 +7,604, sheet sorting #49 +1,068, Chinese and Japanese #50
+13,756. The bundle grows from 480,708 to 519,713 bytes and what Play
sends an arm64 phone from 411,378 to 457,810 bytes, with the three
languages in the base APK since #50. Find previous read slower in both
attempts; the Find check above looked into it:

| Measure | 0.3.0, 1st | 0.4.0, 1st | 0.3.0, 2nd | 0.4.0, 2nd |
| --- | ---: | ---: | ---: | ---: |
| Release APK, all ABIs (bytes) | 218,724 | 249,952 | 218,724 | 249,952 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 817.5 | 758.5 | 1,119 | 1,086.5 |
| The same, minus an empty app's first frame (ms) | 351 | 292 | 524 | 491 |
| large-multiline.csv drawn (ms, median of 8) | 850 | 803 | 1,274.5 | 1,156.5 |
| shuffled-1000000.csv drawn (ms, median of 8) | 798.5 | 808.5 | 1,156.5 | 1,266 |
| giant-record.csv drawn (ms, median of 8) | 1,081 | 1,029 | 1,721.5 | 1,669 |
| PSS after large-multiline.csv (KB) | 26,062 | 26,171 | 26,125.5 | 26,299 |
| Janky frames over 10 swipes, share (software GPU) | 55.91% | 55.42% | 81.34% | 81.73% |
| 90th percentile frame time over 10 swipes (ms) | 69 | 67 | 93 | 89 |
| Find next, no match, large-multiline.csv (ms, median of 4) | 235.5 | 278 | 439.5 | 459.5 |
| Find previous, no match, large-multiline.csv (ms, median of 4) | 89 | 123.5 | 210 | 253 |
| Sort 1,000,001 rows, text (ms) | 743 | 700 | 1,432 | 1,363 |
| large-weather.xlsx rows drawn (ms, median of 3) | 2,358 | 2,460 | 3,596 | 3,597 |

Simplified Chinese and Japanese (#50), main against the branch, budgets
job on the API 34 emulator in the flipped order, run twice on the same
commits (run 49631528716, attempts 1 and 2). The first attempt put the
start 10% to 16% behind and Find previous 36% behind; the second put the
start ahead and Find previous within its range, so both are this
emulator's spread. The budgets job runs in English only:

| Measure | main, 1st | #50, 1st | main, 2nd | #50, 2nd |
| --- | ---: | ---: | ---: | ---: |
| Release APK, all ABIs (bytes) | 236,196 | 249,952 | 236,196 | 249,952 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 892 | 927 | 892.5 | 841 |
| The same, minus an empty app's first frame (ms) | 335 | 370 | 408 | 357 |
| large-multiline.csv drawn (ms, median of 8) | 871.5 | 951 | 883.5 | 908 |
| PSS after large-multiline.csv (KB) | 26,160.5 | 26,248.5 | 26,237 | 26,344.5 |
| Janky frames over 10 swipes, share (software GPU) | 73.09% | 71.87% | 71.55% | 72.25% |
| Find next, no match, large-multiline.csv (ms, median of 4) | 369 | 359.5 | 318 | 387 |
| Find previous, no match, large-multiline.csv (ms, median of 4) | 139.5 | 190 | 149.5 | 160 |
| Sort 1,000,001 rows, text (ms) | 950 | 1,005 | 956 | 980 |

Sorting `.xlsx` sheets (#49), main against the branch, budgets job on the
API 34 emulator in the flipped order (run 49625621051). Nothing on the way
to a CSV file's first rows changed; the format-choosing time of
giant-record.csv moved by 10 ms in code this change does not touch. The
time to sort a sheet is not measured:

| Measure | main | #49 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 235,200 | 236,268 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 911.5 (808 to 1,017) | 901.5 (806 to 1,073) |
| The same, minus an empty app's first frame (ms) | 339 | 329 |
| large-multiline.csv drawn (ms, median of 8) | 917 (842 to 1,103) | 933.5 (853 to 1,023) |
| PSS after large-multiline.csv (KB) | 26,273 | 26,275.5 |
| Choosing the format, giant-record.csv (us) | 11,354.5 (7,004 to 22,582) | 21,160.5 (11,119 to 76,404) |
| Find next, no match, large-multiline.csv (ms, median of 4) | 294.5 (259 to 319) | 319 (278 to 345) |
| Janky frames over 10 swipes, share (software GPU) | 65.09% | 65.67% |
| Sort 1,000,001 rows, text (ms) | 897 | 756 |
| large-weather.xlsx written as CSV (ms, median of 3) | 2,551 | 2,591 |
| large-weather.xlsx rows drawn (ms, median of 3) | 2,988 | 3,087 |

The flipped order (#48) on two builds of the same app code: main against
#48, which changed only the scripts (run 49621299021, 18 cold starts, 8
large-file rounds and 4 Find rounds per build). The 11% does not stay:
rows drawn minus the empty app reads 6.8% apart, and up to about 7% there
is noise on this emulator. Find next and the format-choosing time move
more than 10% on the same code, inside their ranges:

| Measure | main | #48 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 235,200 | 235,272 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 861.5 (715 to 1,007) | 882 (737 to 1,020) |
| The same, minus an empty app's first frame (ms) | 309 | 330 |
| The same, timed first in its round (ms, median of 9) | 880 | 888 |
| The same, timed second in its round (ms, median of 9) | 840 | 874 |
| large-multiline.csv drawn (ms, median of 8) | 920.5 (811 to 979) | 872 (841 to 966) |
| PSS after large-multiline.csv (KB) | 26,108.5 | 26,298.5 |
| Choosing the format, large-multiline.csv (us) | 8,048.5 (5,249 to 36,979) | 10,368.5 (6,231 to 20,356) |
| Find next, no match, large-multiline.csv (ms, median of 4) | 259.5 (250 to 299) | 288.5 (266 to 330) |
| Find previous, no match, large-multiline.csv (ms, median of 4) | 145 (108 to 154) | 140.5 (116 to 166) |
| Janky frames over 10 swipes, share (software GPU) | 56.01% | 55.01% |
| Sort 1,000,001 rows, text (ms) | 878 | 878 |

Windows-1252 text (#46) again with the flipped order, before against
after (#45's merge against #46's merge with this script, run 49614280650,
8 large-file rounds, 18 cold starts and 4 Find rounds per build). Rows
drawn and Find are no slower after #46; the one-sample Find numbers in
#46's own run were noise:

| Measure | before #46 | after #46 |
| --- | ---: | ---: |
| Cold start to rows drawn, weather-stations.csv (ms, median of 18) | 900 (818 to 1,016) | 884 (805 to 1,037) |
| The same, minus an empty app's first frame (ms) | 331 | 314 |
| large-multiline.csv drawn (ms, median of 8) | 942 (850 to 1,019) | 934 (857 to 1,057) |
| Choosing the format, large-multiline.csv (us) | 11,677 (3,593 to 37,680) | 18,736 (4,937 to 39,687) |
| Find next, no match, large-multiline.csv (ms, median of 4) | 258 (243 to 281) | 266 (230 to 306) |
| Find previous, no match, large-multiline.csv (ms, median of 4) | 146 (140 to 155) | 131 (91 to 161) |

More > Encoding (#47), main against the branch, budgets job on the API
34 emulator, 7 rounds with main always first, median and range (run
49610401366). Nothing on the way to the first rows changed:

| Measure | main | #47 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 234,588 | 235,272 |
| Cold start to first frame, weather-stations.csv (ms, median of 9) | 692 | 686 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 9) | 818 (746 to 957) | 871 (775 to 959) |
| large-multiline.csv drawn (ms) | 889 (789 to 939) | 891 (728 to 1,014) |
| PSS after large-multiline.csv (KB) | 26,356 | 26,282 |
| Janky frames over 10 swipes, share (software GPU) | 61.39% | 63.37% |
| Sort 1,000,001 rows, text (ms) | 885 | 848 |

Windows-1252 text (#46), main against the branch, budgets job on the API
34 emulator, 7 alternating rounds, median and range (run 49606307807).
The three large files are plain UTF-8 comma files. Choosing the format now
also reads the first 64 KiB for the encoding; the rows were not drawn
later. Find is one sample each:

| Measure | main | #46 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 232,916 | 234,660 |
| Cold start to first frame, weather-stations.csv (ms, median of 9) | 688 | 704 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 9) | 875 (801 to 940) | 911 (777 to 966) |
| large-multiline.csv drawn (ms) | 987 (821 to 1,147) | 936 (784 to 1,058) |
| Choosing the format, large-multiline.csv (us) | 8,587 (3,595 to 19,610) | 12,790 (3,834 to 43,163) |
| shuffled-1000000.csv drawn (ms) | 947 (886 to 989) | 884 (790 to 1,045) |
| giant-record.csv drawn (ms) | 1,274 (1,187 to 1,361) | 1,278 (1,157 to 1,396) |
| Choosing the format, giant-record.csv (us) | 9,987 (4,147 to 30,415) | 16,779 (7,968 to 35,201) |
| Indexing large-multiline.csv (ms) | 117 (78 to 217) | 117 (83 to 154) |
| PSS after large-multiline.csv (KB) | 26,292 | 26,112 |
| Janky frames over 10 swipes, share (software GPU) | 61.34% | 63.6% |
| Find next, no match, large-multiline.csv (ms) | 246 | 270 |
| Find previous, no match, large-multiline.csv (ms) | 134 | 156 |
| Sort 1,000,001 rows, text (ms) | 866 | 872 |

More > Separator (#45), main against the branch, budgets job on the API
34 emulator, 7 alternating rounds, median and range (run 49596576289).
This runner was slower than #44's on both sides. Nothing on the way to the
first rows changed; the ranges of the cold start overlap almost fully:

| Measure | main | #45 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 232,068 | 232,988 |
| Cold start to first frame, weather-stations.csv (ms, median of 9) | 1,004 | 1,009 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 9) | 1,286 (1,104 to 1,416) | 1,340 (1,148 to 1,469) |
| large-multiline.csv drawn (ms) | 1,319 (1,299 to 1,565) | 1,326 (1,267 to 1,651) |
| Indexing large-multiline.csv (ms) | 220 (174 to 341) | 198 (171 to 240) |
| PSS after large-multiline.csv (KB) | 26,139 | 26,119 |
| Janky frames over 10 swipes, share (software GPU) | 82.52% | 82.71% |
| Find next, no match, large-multiline.csv (ms) | 463 | 454 |
| Find previous, no match, large-multiline.csv (ms) | 234 | 221 |
| Sort 1,000,001 rows, text (ms) | 1,506 | 1,469 |

Separators (#44), main against the branch, budgets job on the API 34
emulator, 7 alternating rounds, median and range (run 49590982860).
Choosing the format reads the first 64 KiB and runs the detection; the
two large comma files were not drawn later:

| Measure | main | #44 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 227,884 | 232,140 |
| Cold start to first frame, weather-stations.csv (ms, median of 9) | 799 | 833 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 9) | 1,100 | 1,077 |
| large-multiline.csv drawn (ms) | 1,182 (1,081 to 1,293) | 1,112 (1,048 to 1,278) |
| shuffled-1000000.csv drawn (ms) | 1,137 (1,048 to 1,464) | 1,090 (1,016 to 1,195) |
| giant-record.csv drawn (ms) | 1,668 (1,556 to 1,747) | 1,759 (1,688 to 1,884) |
| Choosing the format, large-multiline.csv (us) | NA | 22,879 (7,382 to 25,264) |
| Choosing the format, shuffled-1000000.csv (us) | NA | 6,220 (3,730 to 12,742) |
| Indexing large-multiline.csv (ms) | 169 (141 to 254) | 185 (163 to 240) |
| PSS after large-multiline.csv (KB) | 26,249 | 26,293 |
| Janky frames over 10 swipes, share (software GPU) | 78.95% | 79.49% |
| Find next, no match, large-multiline.csv (ms) | 447 | 433 |
| Find previous, no match, large-multiline.csv (ms) | 205 | 214 |
| Sort 1,000,001 rows, text (ms) | 1,407 | 1,490 |

The byte order mark (#42), main against the branch, budgets job on the
API 34 emulator, 7 alternating rounds, median and range (run 49559447214).
This runner was slower than #43's on both sides. Find is one sample each;
Find previous read 166 against 203 ms here and 160 against 146 ms in run
49549737027, and the plan's run on identical code read 160 and 178 ms:

| Measure | main | #42 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 227,296 | 227,956 |
| Cold start to first frame, weather-stations.csv (ms, median of 9) | 862 | 802 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 9) | 1,127 | 1,095 |
| Indexing large-multiline.csv (ms) | 216 (173 to 303) | 237 (182 to 290) |
| Indexing giant-record.csv (ms) | 713 (695 to 754) | 777 (664 to 788) |
| PSS after large-multiline.csv (KB) | 26,221 | 26,286 |
| Janky frames over 10 swipes, share (software GPU) | 78.43% | 82.2% |
| Find next, no match, large-multiline.csv (ms) | 431 | 439 |
| Find previous, no match, large-multiline.csv (ms) | 166 | 203 |
| Sort 1,000,001 rows, text (ms) | 1,373 | 1,436 |
| System switch to dark until rows drawn (ms, one sample) | 52 | 44 |

The app's version (#43), main against the branch, budgets job on the API
34 emulator, 7 alternating rounds, median and range (run 49545065594).
This runner was slower than #41's on both sides:

| Measure | main | #43 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 227,100 | 227,368 |
| Cold start to first frame, weather-stations.csv (ms, median of 9) | 681 | 705 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 9) | 886 | 905 |
| large-multiline.csv drawn (ms) | 1,001 (916 to 1,095) | 967 (908 to 1,065) |
| shuffled-1000000.csv drawn (ms) | 949 (839 to 1,070) | 973 (909 to 1,112) |
| PSS after large-multiline.csv (KB) | 26,022 | 26,214 |
| Janky frames over 10 swipes, share (software GPU) | 64.17% | 62.89% |
| Sort 1,000,001 rows, text (ms) | 858 | 843 |
| System switch to dark until rows drawn (ms, one sample) | 42 | 42 |

Interface text in string resources (#41), main against the branch, budgets
job on the API 34 emulator, 7 alternating rounds, median and range (run
49541729034):

| Measure | main | #41 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 218,724 | 227,172 |
| Cold start to rows drawn, weather-stations.csv (ms, median of 9) | 687 | 702 |
| large-multiline.csv drawn (ms) | 732 (692 to 754) | 754 (726 to 801) |
| shuffled-1000000.csv drawn (ms) | 675 (568 to 807) | 729 (715 to 816) |
| PSS after large-multiline.csv (KB) | 26,206 | 26,355 |
| Janky frames over 10 swipes, share (software GPU) | 36.02% | 36.05% |
| Sort 1,000,001 rows, text (ms) | 698 | 715 |
| System switch to dark until rows drawn (ms, one sample) | 27 | 56 |

The dark switch is one sample timed from the host; in #40's first run,
with the same app code on both sides, it read 94 and 54 ms.

0.4.0 baseline: main against the same app code, release builds, budgets
job on the API 34 emulator (pixel_6 profile, SwiftShader), 7 alternating
rounds per large file, median and range (run 49531694107, #40):

| Measure | main | same code |
| --- | ---: | ---: |
| large-multiline.csv (100,001 rows) drawn (ms) | 967 (790 to 1,049) | 924 (861 to 1,005) |
| Indexing large-multiline.csv (ms) | 180 (136 to 266) | 175 (117 to 216) |
| PSS after large-multiline.csv (KB) | 26,129 | 25,772 |
| shuffled-1000000.csv (1,000,001 rows) drawn (ms) | 986 (884 to 1,087) | 919 (827 to 1,042) |
| Indexing shuffled-1000000.csv (ms) | 312 (242 to 359) | 336 (261 to 402) |
| giant-record.csv (64 MiB in one record) drawn (ms) | 1,226 (1,137 to 1,309) | 1,280 (1,168 to 1,423) |
| Janky frames over 10 swipes (software GPU) | 154 (147 to 180) | 149 (134 to 176) |
| Sort 1,000,001 rows, text (ms) | 850 | 840 |

0.3.0 against 0.2.0, release builds, budgets job on the API 34 emulator,
with `base` = `v0.2.0` (CI run 44387335223):

| Measure | 0.2.0 | 0.3.0 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 216,556 | 218,796 |
| First frame minus the empty app (ms) | 194 | 163 |
| Rows drawn minus the empty app (ms) | 392 | 349 |
| large-multiline.csv drawn after a cold start (ms) | 768 | 734 |
| PSS after large-multiline.csv (KB) | 26,181 | 26,162 |
| Janky frames over 10 swipes (software GPU) | 159 | 144 |
| Find previous, no match, 100,001 rows (ms) | 101 | 102 |
| System switch to dark until rows drawn (ms) | 41 | 36 |
| Sort 1,000,001 rows, text (ms) | 787 | 787 |
| Peak PSS while sorting (KB) | 60,137 | 60,798 |
| 13 zoom changes, median until the next frame (ms) | 16 | 16 |

The same comparison in three other runs, first frame and rows drawn minus
the empty app (0.2.0, then 0.3.0): run 44383486528, 154 and 221, 474 and
540 ms (empty app 714 ms, the slowest emulator); run 44387328730, 48 and
109, 239 and 254 ms; run 44337327373 (main with Copy row and Hide columns),
208 and 220, 546 and 514 ms. Across the four runs the medians are 174 and
192 ms for the first frame and 433 and 434 ms for the rows: the first
frame varies more between runs than between versions, and nothing in
0.3.0 runs before it.

0.2.0 against 0.1.2, release builds, budgets job on the API 34 emulator.
"0.1.2" is main in the run of #14 (41982387830).

| Measure | 0.1.2 | 0.2.0 |
| --- | ---: | ---: |
| Release APK, all ABIs (bytes) | 217,221 | 216,628 |
| First frame minus the empty app (ms) | 51 | 89 |
| Rows drawn minus the empty app (ms) | 354 | 267 |
| PSS after large-multiline.csv (KB) | 25,297 | 26,169 |
| Find previous, no match, 100,001 rows (ms) | 2,654 | 190 to 221 |
| System switch to dark until rows drawn (ms) | 424 | 33 |
| Sort 1,000,001 rows, text (ms) | NA | 1,091 to 1,490 |
| Peak PSS while sorting 1,000,001 rows (KB) | NA | 57,812 |

The 0.2.0 column is from run 42178980021 (#27), sort and Find from
runs 41988225938 and 41987717205. Since #27 (run 42178980021) the first
frame is 89 ms and rows 267 ms over the empty app, against 51 and 354 ms
for 0.1.2. Two identical builds differed by 65 ms in a control run
(42177209022), so the first frame is within the emulator's spread of
0.1.2.

Earlier numbers:

From the budgets job on an API 34 emulator (SwiftShader, no GPU), PR #2,
run 40841223895. The empty app took 1,484 ms to its first frame there.

| Measure | Value |
| --- | ---: |
| Release APK, all ABIs | 204,053 bytes |
| First frame minus the empty app, weather-stations.csv | -62 ms (no slower than the empty app) |
| Rows drawn minus the empty app's first frame, weather-stations.csv | 726 ms |
| large-multiline.csv (100,001 rows) drawn after a cold start | 2,474 ms |
| Indexing all 100,001 rows | 461 ms |
| App PSS after weather-stations.csv | 22,575 KB |
| App PSS after large-multiline.csv | 26,935 KB |
| Janky frames over 10 swipes (software GPU, not a budget check) | 67 of 68 |

For .xlsx, PR #4, run 40876588303 (empty app 704 ms to its first frame):

| Measure | Value |
| --- | ---: |
| Release APK, all ABIs | 217,293 bytes |
| Writing the sheet of large-weather.xlsx (100,001 rows) as CSV | 3,138 ms |
| large-weather.xlsx rows drawn after a cold start | 3,716 ms |
| App PSS after large-weather.xlsx | 24,339 KB |

## Phone test

The emulator in CI has no GPU, so its start times and jank do not show what
a phone does. This is the check to run on a real phone. It takes about ten
minutes.

### Install

From the release page on GitHub, download onto the phone:

- `LeanRows-0.4.0.apk`: the release build (minified), signed with a throwaway
  key. Use this one for timing.
- `LeanRows-0.4.0-debug.apk`: the debug build, for comparison only. It is slower
  by design.
- `empty-app.apk`: an app with one empty screen, for the start-time
  baseline with adb (it has no launcher icon).
- `LeanRows-0.4.0-phone-test-files.zip`: the files below. Unzip it into
  Downloads.

Open the APK from the browser's downloads or the Files app and allow the
install when Android asks. Both APKs have the same package name, so the
second replaces the first. To check a download, compare it with its
`.sha256` file.

### Start time

1. Settings > Apps > LeanRows > Force stop.
2. Start a screen recording (Quick Settings > Screen record), then in the
   Files app tap `weather-stations.csv` in Downloads and choose LeanRows.
3. Stop the recording when the rows appear. Step through the recording frame
   by frame and note the time from the tap until the rows are on screen.
4. Repeat steps 1 to 3 three times and keep the middle value.
5. Do the same with an app that does very little (for example the
   Calculator), and subtract its time: that difference is the number the
   budget means. The budget is under 1 second.

With a computer and adb the system measures it:

```sh
# Start from the launcher icon to the first frame (TotalTime, in ms):
adb shell am force-stop io.github.abooodbah.leanrows
adb shell am start-activity -W -n io.github.abooodbah.leanrows/.MainActivity

# Opening weather-stations.csv: force-stop, clear the log, open the file from the
# Files app as in step 2, then read the time the app reports when the
# content is on screen:
adb shell am force-stop io.github.abooodbah.leanrows
adb logcat -c
adb logcat -d | grep "Fully drawn io.github.abooodbah.leanrows"
```

For the baseline, install `empty-app.apk` from the same release (one
empty screen, no libraries; the same app CI subtracts) and time it the same
way:

```sh
adb install empty-app.apk
adb shell am force-stop io.github.abooodbah.leanrows.baseline
adb shell am start-activity -W -n io.github.abooodbah.leanrows.baseline/.EmptyActivity
```

### Scrolling

1. Settings > System > Developer options > Profile HWUI rendering > On
   screen as bars. (Developer options appear after tapping Build number
   seven times in Settings > About phone.)
2. Open `large-multiline.csv`. Flick down through large-multiline.csv for about 10 seconds, then drag the fast scroller from top to bottom and back, then drag the table sideways a few times.
3. Note how often bars cross the green line, and whether anything stutters
   or shows blank areas.

With adb: `adb shell dumpsys gfxinfo io.github.abooodbah.leanrows reset`, scroll,
then `adb shell dumpsys gfxinfo io.github.abooodbah.leanrows` and note "Janky
frames" and "90th percentile".

### Memory

After scrolling `large-multiline.csv`: `adb shell dumpsys meminfo io.github.abooodbah.leanrows`
(TOTAL PSS).

### Excel workbook

1. Force stop LeanRows, then open `large-weather.xlsx` from the Files app.
   Note the time from the tap until the rows are on screen, as for the start
   time above. The status line shows "Reading sheet" while it is written out.
2. Open `features.xlsx`. The Sheet button lists Readings and Notes (the
   hidden sheet Lookup is not offered). Check that dates show as 2026-01-01.

With adb, after opening the workbook: `adb logcat -d -s LeanRows:I` shows
"wrote sheet 1 as 100001 CSV rows in N ms".

### Sorting

1. Open `large-multiline.csv`. Tap the title "Column 1". The status line
   shows the progress; note how long it takes until it says "sorted by
   Column 1, text, ascending". Tap the title again: the order reverses.
2. Long-press "Column 3" and choose Sort numbers ascending. Tap Row: the
   file's own order comes back.
3. Sort again and tap Cancel while it runs: the order you had stays.

With adb: `adb logcat -d -s LeanRows:I` shows "sorted N rows by column C in
M ms".

### Hiding columns and Copy row

1. Open `weather-stations.csv`. Long-press the title "Column 3": the menu
   has the four sort orders, Restore source order, Hide column and Show
   all columns. Choose Hide column. The station names go, Column 4 moves
   into their place, and the status line says "1 column hidden".
2. Tap a cell and choose Copy row. Paste it into a note: the row number and
   the cells, with tabs between them and no station name.
3. More (⋮) > Show all columns brings Column 3 back.

### Sorting a sheet

1. Open `large-weather.xlsx` and tap the title "A". Note how long it takes
   until the status line says the sheet is sorted.
2. Open `features.xlsx`, long-press the title "C" (Taken on) and choose
   Sort numbers ascending: the dates sort in time order.

### Languages

1. Open the settings and choose 简体中文, then 日本語: the toolbar, the
   status line, the column titles and the settings sheet change at once,
   and the open file stays where it was.
2. Choose System. If the phone is in English, the app is in English again.
3. On a narrow phone, check that nothing in the toolbar, the find bar or the
   settings sheet is cut off in Chinese and Japanese.

### Themes

Tap the dot in the toolbar five times: System, Light, Dark, Dim, Dusk and
back. Open the settings (the sliders button), pick a theme, and zoom the
table in and out. Close and open the app: both are kept.

### What to send back

Phone model, Android version, the three start times and the empty-app time,
what the scrolling bars looked like, the workbook time, the sort times, the
phone's width in dp if the languages check found text cut off, and the
memory numbers if you used adb.
