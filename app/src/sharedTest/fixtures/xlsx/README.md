# .xlsx test files

Written by `tools/xlsx-fixtures/make.py` with real spreadsheet writers,
except the three copied from the desktop repository for sorting. The
expected rows in `expected/` come from `tools/xlsx-fixtures/oracle.py`, a
second implementation of the rules in `docs/XLSX.md` that reads the raw XML.

| File | Written by | What it holds |
| --- | --- | --- |
| `weather-stations.xlsx` | LibreOffice 24.2.7.2, from the desktop fixture `weather-stations.csv` | 1,441 rows; numbers LibreOffice recognised are stored as numbers |
| `document-smoke.xlsx` | LibreOffice 24.2.7.2, from the desktop fixture `document-smoke.csv` | a small sheet |
| `inline-quoted.xlsx` | LibreOffice 24.2.7.2, from the desktop fixture `inline-quoted.csv` | quotes, commas and a line break in cells |
| `features.xlsx` | XlsxWriter 3.2.9 | three sheets, one hidden; dates, date-times, times, a custom date format, booleans, an error, formulas with stored results, a percentage, a currency format, a line break, a gap of two rows, a cell in column L, rich text, spaces, a tab, non-Latin text |
| `inline-strings.xlsx` | XlsxWriter 3.2.9, constant-memory mode | strings stored inline in the sheet, not shared |
| `date-1904.xlsx` | XlsxWriter 3.2.9 | dates in the 1904 date system |
| `openpyxl-stations.xlsx` | openpyxl 3.1.5 | 25 rows of the weather data, a date and a boolean |
| `openpyxl-builtin-formats.xlsx` | openpyxl 3.1.5 | Excel's built-in date and time formats 14 to 22 and 45 to 47, and dates before March 1900 |
| `not-a-workbook.docx` | LibreOffice 24.2.7.2, from the desktop fixture `document-smoke.csv` | a Word document, also a zip, that is not a workbook |
| `large-weather.xlsx` | XlsxWriter 3.2.9, constant-memory mode | 100,000 data rows: the desktop weather readings, repeated |
| `openpyxl-features.xlsx` | openpyxl 3.1.5, copied from the desktop repository's `tests/fixtures/xlsx/` at `v0.8.0` (SHA-256 `fa1c87f04e9e223b2542211731a8d29975af76e2cca74a849f2ed6bae527faa8`) | the desktop's sort test workbook: a hidden first sheet, then Types (every kind of cell, 1900 serials 0 and 59 to 61), Sparse (cells up to row 1,048,576 and column BR) and Second visible |
| `edited-sort-quotes.xlsx` | the desktop's `generate.py`, copied from the same place (SHA-256 `80c3efd5e0989c5164e5eb52a1cf14b7e8ad37559616251bba78e9273a394398`) | six inline strings with quotes, a comma and a line break |
| `edited-sort-utf8.xlsx` | the desktop's `generate.py`, copied from the same place (SHA-256 `ae0e56dcf66aac736fc62f2980d3736b106bb40b04174a24242ee780b4d8553e`) | é, Ä, Ω and a, whose UTF-8 order differs from their bytes read as Windows-1252 |
| `hostile/truncated.xlsx` | the first half of `features.xlsx` | an interrupted download |
| `hostile/doctype.xlsx` | `features.xlsx` with a DOCTYPE and an entity added to its shared strings | refused |
| `hostile/zip-bomb.xlsx` | `features.xlsx` with its first sheet replaced by 1.5 GiB of empty rows that deflate to 2.3 MB | refused by counting |

XlsxWriter writes "Microsoft Excel" as the application name in
`docProps/app.xml`, as Excel does; these files were not written by Excel.
None of the files was written by Microsoft Excel itself; that is a known gap.

Running the script again rewrites every file. LibreOffice and XlsxWriter put
the time in `docProps/core.xml`, so the bytes change while the cells do not;
run `oracle.py` afterwards.
