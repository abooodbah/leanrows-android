# LeanRows for Android

A read-only viewer for large CSV, TSV, JSON Lines and log files, and Excel
.xlsx workbooks, on Android.
It is the Android companion to the desktop app at
https://github.com/abooodbah/leanrows and shows rows the same way: one scan
to find where rows start, then only the rows on screen are read.

An .xlsx sheet is written as CSV into the app's cache and shown by the same
row engine. The rules for cell text and the limits are in
[docs/XLSX.md](docs/XLSX.md).

Tap a cell to see its whole text. The cell dialog copies the cell, or the
whole row: its number and every cell, separated by tabs, as desktop
LeanRows copies a row.

Tap a column title to sort the whole file by it, as desktop LeanRows 0.4.0
does: tap again to reverse, long-press for text or numeric order, tap Row
for the file's own order. Rows keep their own numbers. A sort uses at most
about 8 MB of memory and temporary files in the app's cache. Excel sheets
sort as desktop LeanRows 0.8.0 sorts them: text order uses the text they
show, and numeric order the stored values, so dates and times sort in time
order among the numbers.

Long-press a column title and choose Hide column to take it out of the
view, as desktop LeanRows 0.6.0 does; Show all columns, on the same menu,
brings every hidden column back. The More menu (⋮) has Hide column… with a
list of the shown columns, and Show all columns. The file is not changed and
hidden columns are not remembered: another file or another sheet shows every column. The last
shown column cannot be hidden. Hidden columns are left out of Copy row and
of sideways panning. A sorted column stays sorted when it is hidden, and the
status line says so. Find still searches whole rows, hidden columns
included, and says so while it shows a result.

A file opens where you stopped the last time: at the same top row, the same
first column and, in a workbook, the same sheet. A sorted view is not
remembered; the file opens in its own order, at the place you had before the
sort. A file that grew opens at the old row, and one that is shorter now at
its last row. Settings > Forget all remembered places removes them. The
rules are the desktop's, in its
[ADR 0008](https://github.com/abooodbah/leanrows/blob/main/docs/adr/0008-remembered-places.md).

A CSV file separated by semicolons, tabs or pipes opens in columns, as in
desktop LeanRows 0.8.0 and with its rules: a first line such as `sep=;`
decides, or else the first 64 KiB of the file do. The status line names a
separator other than the comma. More > Separator reads the open file again
with a comma, semicolon, tab or pipe.

A file that is not UTF-8 is read as Windows-1252, as desktop LeanRows 0.8.0
does, and the status line names the encoding. More > Encoding reads the open
file again as UTF-8 or Windows-1252.

The interface is in English, Simplified Chinese and Japanese, as desktop
LeanRows is since 0.7.0, with the desktop's own Chinese and Japanese text.
Text that only the Android app has stays in English. The System language
follows the phone.

The app has LeanMark's five themes (System, Light, Dark, Dim, Dusk), a theme
button with a coloured dot, and a settings sheet with the theme, the
table zoom, the language (System, English, 简体中文, 日本語), the remembered
places and the app's version. What changed in each release is in [CHANGELOG.md](CHANGELOG.md),
and the notes for each GitHub release from 0.3.0 on are in
[docs/releases/](docs/releases/).

Work in progress. The latest release is 0.4.0. The app is in a closed test
on Google Play and not yet public there.

## Try it (closed test)

LeanRows for Android is in a closed test on Google Play before its public release.
To try it, follow the steps below or on the [LeanRows for Android site](https://abooodbah.github.io/leanrows-android/):

1. Join the [Lean Apps testers group](https://groups.google.com/g/lean-apps-testers) with the Google account you use
   on your phone.
2. On your phone, open the [LeanRows tester page](https://play.google.com/apps/testing/io.github.abooodbah.leanrows), tap
   **Become a tester**, then install LeanRows from Google Play.

If the tester page says the app is not available yet, Google is still reviewing
the test; try again a day later. Google asks testers to keep the app installed
for 14 days. The APK is also attached to each
[Android release](https://github.com/abooodbah/leanrows-android/releases).

## Building

You need JDK 17 and the Android SDK (platform 36). Then:

```sh
./gradlew lint testDebugUnitTest assembleRelease bundleRelease
```

Instrumented tests need a running emulator or a connected device:

```sh
./gradlew connectedDebugAndroidTest
```

CI runs all of these on every pull request, with the instrumented tests on
API 26 and API 34 emulators.

## Privacy

The app requests no permissions, including no network permission. Files are
read with the access the opening app grants and are never changed.

The app keeps your settings and the places where you stopped on the phone.
For each of the last 1,000 files a place is one line of numbers: a hash of
the file's first 16 KiB (for a workbook, of its list of parts), the sheet,
row and column, and a row start with a hash of the bytes around it. No file
name, address or text is kept. The line is in the app's private folder that
Android does not back up, and Settings > Forget all remembered places
deletes it.

## Signing for Google Play

Release APKs attached to GitHub releases are signed with the maintainer's
release key, which stays the same from version to version. A local release
build without a key comes out unsigned. Google Play needs a bundle signed with
your own upload key. The
key stays on your computer: never commit it, and never put its password in
this repository. `.gitignore` already excludes `*.jks`, `*.keystore` and
`keystore.properties`.

1. Create the upload key once. `keytool` comes with the JDK:

   ```sh
   keytool -genkeypair -v -keystore ~/keys/leanrows-upload.jks \
     -alias upload -keyalg RSA -keysize 4096 -validity 10000
   ```

   Keep a backup of the file and its password somewhere safe. If you lose it,
   Google can reset the upload key, but that takes a support request.

2. Tell Gradle where it is. Create `keystore.properties` in the repository
   root (it is ignored by git):

   ```properties
   storeFile=/home/you/keys/leanrows-upload.jks
   storePassword=...
   keyAlias=upload
   keyPassword=...
   ```

3. Build the signed bundle:

   ```sh
   ./gradlew :app:bundleRelease
   ```

   The file is `app/build/outputs/bundle/release/app-release.aab`.

4. In Play Console, create the app, accept Play App Signing, and upload that
   bundle. Google keeps the app signing key; your key only proves uploads come
   from you.

The bundle attached to a GitHub release is signed with the maintainer's
release key, not the upload key, so it is not the one for Play. Build that
one yourself as above. The maintainer's own Play bundle comes from the
"Play bundle" workflow, which signs it with the upload key from the
repository secrets and keeps it as a workflow artifact, not on the release.

## Checking a download

Each file on a release has a `.sha256` file next to it with its SHA-256 sum.
Releases after 0.2.0 also carry a build provenance attestation: a record,
signed through GitHub, that the APK or bundle was built by this repository's
"Release files" workflow from the tagged source. To check a file with the
GitHub CLI:

```sh
gh attestation verify LeanRows-0.4.0.apk --repo abooodbah/leanrows-android
```

This shows where the file was built. It is not code signing: the APK's
signature is what Android checks when it installs the app.

## Store listing

`store/` holds what Play Console asks for: the short and full
descriptions, the data safety and content rating answers, the closed-test
plan (`store/closed-test.md`), and two screenshots taken on an emulator by
the `screenshots` CI job (`scripts/screenshots.sh`): `weather-stations.csv`
in the light theme, and in the dark theme a file from the desktop's tests
that is separated by semicolons, with the separator named in the status
line.
