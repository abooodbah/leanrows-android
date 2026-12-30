package io.github.abooodbah.leanrows

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The remembered places, with the desktop's examples (its places.rs). */
class PlacesTest {
    private fun at(row: Long) = Place(row = row)
    private fun text(bytes: String) = FileKey.text(bytes.toByteArray())
    private fun Places.row(bytes: String) = get(text(bytes))?.row

    @Test fun hashesAndLinesAreTheOnesTheDesktopWrites() {
        assertEquals(java.lang.Long.parseUnsignedLong("cbf29ce484222325", 16), Hash.of(ByteArray(0)))
        assertEquals(java.lang.Long.parseUnsignedLong("af63dc4c8601ec8c", 16), Hash.of("a".toByteArray()))
        assertEquals(java.lang.Long.parseUnsignedLong("85944171f73967e8", 16), Hash.of("foobar".toByteArray()))
        assertEquals(Hash.of(byteArrayOf(1, 2, 0, 0, 0, 0, 0, 0)), Hash.with(Hash.START, 513))
        val place = Place(sheet = 2, row = 1_234_567, column = 9, anchorRow = 1_234_000, anchorOffset = 98_765_432, evidence = 0xab)
        val places = Places()
        assertTrue(places.set(text("foobar"), place))
        val line = "v1 85944171f73967e8 6 0000000000000000 2 1234567 9 1234000 98765432 00000000000000ab\n"
        assertEquals(line, places.toText())
        assertEquals(place, Places.parse(line).get(text("foobar")))
        assertEquals(place, Places.parseFor(line, text("foobar")).get(text("foobar")))
    }

    @Test fun linesThatBreakTheRulesAreDroppedAndTheRestStay() {
        val good = "v1 85944171f73967e8 6 0000000000000000 0 5 0 5 60 00000000000000ab"
        val bad = listOf(
            "",
            "v2 85944171f73967e8 6 0000000000000000 0 5 0 5 60 00000000000000ab",
            "v1 85944171F73967E8 6 0000000000000000 0 5 0 5 60 00000000000000ab",
            "v1 85944171f73967e8 6 0000000000000000 0 5 0 6 60 00000000000000ab",
            "v1 85944171f73967e8 16385 0000000000000000 0 5 0 5 60 00000000000000ab",
            "v1 85944171f73967e8 6 0000000000000000 0 -5 0 5 60 00000000000000ab",
            "v1 85944171f73967e8 6 0000000000000000 0 +5 0 5 60 00000000000000ab",
            "v1 85944171f73967e8 6 0000000000000000 0 99999999999999999999 0 5 60 00000000000000ab",
            "v1 85944171f73967e8 6 0000000000000000 0 5 0 5 60",
            "v1 85944171f73967e8 6 0000000000000000 0 5 0 5 60 00000000000000ab x",
            "v1 85944171f73967e8 99999999999999999999 0000000000000000 0 5 0 5 60 00000000000000ab",
            "v1 85944171f73967e8 ",
            "\u00ff\u0000",
        )
        for (line in bad) {
            assertEquals(line, 0, Places.parse(line).size)
            val mixed = "$line\n$good\n$line"
            assertEquals(line, "$good\n", Places.parse(mixed).toText())
            assertEquals(line, 5L, Places.parseFor(mixed, text("foobar")).row("foobar"))
        }
    }

    @Test fun aFileThatGrewKeepsItsPlaceAndAnotherFileHasNone() {
        val places = Places()
        places.set(text("id,name\n1,a\n"), at(3))
        assertEquals("grew", 3L, places.row("id,name\n1,a\n2,b\n"))
        assertNull("another file", places.row("id,name\n9,z\n"))
        assertNull("the start of the file", places.row("id,name\n"))
        assertNull("an empty file", places.row(""))
        // Bytes past the head are not looked at.
        val long = "x".repeat(FileKey.HEAD_BYTES)
        places.set(text(long), at(4))
        assertEquals(4L, places.row(long + "y"))
        // The longest start that is still there wins, whatever was saved last.
        places.set(text("id,name\n1,a\n2,b\n"), at(8))
        places.set(text("id,name\n1,a\n"), at(9))
        assertEquals(8L, places.row("id,name\n1,a\n2,b\n3,c\n"))
        places.set(text("id,name\n1,a\n2,b\n"), at(7))
        assertEquals("saved in the other order", 7L, places.row("id,name\n1,a\n2,b\n3,c\n"))
    }

    @Test fun readingTheStoreForOneFileFindsWhatReadingAllOfItFinds() {
        val files = listOf(text("a,b\r\n1,2\r\n"), text("a,b\r\n1,2\r\n3,4\r\n"), text("other"), FileKey.workbook(7), FileKey.workbook(-8))
        val places = Places()
        for ((index, file) in files.withIndex()) assertTrue(places.set(file, at(index + 5L)))
        val stored = "damaged\n" + places.toText() + "v1 zz\n"
        var found = 0
        for (file in files + text("none") + text("") + FileKey.workbook(9)) {
            val one = Places.parseFor(stored, file).get(file)
            assertEquals(Places.parse(stored).get(file), one)
            if (one != null) found++
        }
        assertEquals(files.size, found)
    }

    @Test fun aWorkbookAndATextFileAreNeverTheSameFile() {
        val places = Places()
        val key = FileKey.workbook(Hash.of("aa".toByteArray()))
        // The sheet is a place even at its top.
        assertTrue(places.set(key, Place(sheet = 1)))
        assertNull(places.row("aa"))
        assertEquals(Place(sheet = 1), places.get(key))
        assertNull(places.get(FileKey.workbook(1)))
    }

    @Test fun theStartOfAFileIsSavedOnlyOverAPlace() {
        val places = Places()
        assertFalse(places.set(text("aa"), at(0)))
        assertEquals(0, places.size)
        assertTrue(places.set(text("aa"), at(9)))
        assertTrue(places.set(text("aa"), at(0)))
        assertEquals(0L, places.row("aa"))
        assertEquals(1, places.size)
        assertFalse("a place that is not one", places.set(text("aa"), Place(row = 1, anchorRow = 2)))
    }

    @Test fun theOldestPlacesGoFirstAndASavedFileIsTheNewest() {
        val places = Places()
        for (file in 1..Places.MAX_PLACES) places.set(text("file $file."), at(file.toLong()))
        places.set(text("file 1."), at(70))
        places.set(text("one more"), at(5))
        assertEquals(Places.MAX_PLACES, places.size)
        assertEquals(70L, places.row("file 1."))
        assertNull(places.row("file 2."))
        assertEquals(3L, places.row("file 3."))
        assertTrue(places.toText().length < Places.MAX_FILE_BYTES)
        assertEquals(places.toText(), Places.parse(places.toText() + places.toText()).toText())
    }

    @Test fun theStoreSurvivesDamageAndCanBeForgotten() {
        val folder = Files.createTempDirectory("places").toFile()
        try {
            val file = File(folder, "deep/places.txt")
            val store = PlaceStore(file)
            assertNull(store.find(text("aa")))
            assertTrue("nothing to forget", store.forgetAll())
            store.save(text("aa"), at(4))
            assertEquals(4L, store.find(text("aa"))?.row)
            file.writeBytes(byteArrayOf(-1, 0, 'n'.code.toByte(), '\n'.code.toByte()))
            assertNull(store.find(text("aa")))
            store.save(text("aa"), at(5))
            store.save(text("bb"), at(6))
            store.finishWrites()
            assertEquals(listOf(5L, 6L), listOf(store.find(text("aa"))?.row, store.find(text("bb"))?.row))
            assertEquals("only the store is left", listOf("places.txt"), file.parentFile!!.list()!!.toList())
            assertTrue(store.forgetAll())
            assertFalse(file.exists())
            assertNull(store.find(text("aa")))
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test fun aWorkbookIsRecognisedByItsParts() {
        val folder = File("src/sharedTest/fixtures/xlsx")
        val keys = listOf("features.xlsx", "openpyxl-stations.xlsx").map { name ->
            val first = XlsxBook.open(File(folder, name)).use { it.key.content() }
            assertEquals(first, XlsxBook.open(File(folder, name)).use { it.key.content() })
            first
        }
        assertEquals(2, keys.filter { it != Hash.START }.toSet().size)
    }
}
