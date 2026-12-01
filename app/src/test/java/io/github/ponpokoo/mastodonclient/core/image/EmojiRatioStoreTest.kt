package io.github.ponpokoo.mastodonclient.core.image

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EmojiRatioStoreTest {
    @get:Rule val tempFolder = TemporaryFolder()

    @Test fun persistsAndReloadsValidRatiosAcrossInstances() = runBlocking {
        val file = File(tempFolder.root, "ratios.tsv")
        val writer = EmojiRatioStore(file, persistDelayMs = 0L, ioDispatcher = Dispatchers.Unconfined)
        assertTrue(writer.putAll(mapOf("https://a.test/wide.png" to 4.5f, "https://a.test/sq.png" to 1.0f)))
        writer.flush()

        val reader = EmojiRatioStore(file, persistDelayMs = 0L, ioDispatcher = Dispatchers.Unconfined)
        reader.ensureLoaded()
        assertEquals(4.5f, reader.get("https://a.test/wide.png")!!, 0.001f)
        assertEquals(1.0f, reader.get("https://a.test/sq.png")!!, 0.001f)
    }

    @Test fun ignoresInvalidEntriesAndMalformedDiskLines() = runBlocking {
        val file = File(tempFolder.root, "ratios.tsv")
        file.writeText(
            """
            malformed-line
            not-a-float	https://a.test/bad.png
            0.0	https://a.test/zero.png
            -2.0	https://a.test/neg.png
            NaN	https://a.test/nan.png
            3.25	https://a.test/good.png
            """.trimIndent(),
        )
        val store = EmojiRatioStore(file, persistDelayMs = 0L, ioDispatcher = Dispatchers.Unconfined)
        store.ensureLoaded()
        assertEquals(mapOf("https://a.test/good.png" to 3.25f), store.snapshot(listOf(
            "https://a.test/bad.png",
            "https://a.test/zero.png",
            "https://a.test/neg.png",
            "https://a.test/nan.png",
            "https://a.test/good.png",
        )))
        assertFalse(store.put("", 2f))
        assertFalse(store.put("https://a.test/tab\turl", 2f))
        assertFalse(store.put("https://a.test/nl\nurl", 2f))
        assertFalse(store.put("https://a.test/inf", Float.POSITIVE_INFINITY))
    }

    @Test fun enforcesLruLimitAndClearDeletesMemoryAndFile() = runBlocking {
        val file = File(tempFolder.root, "ratios.tsv")
        val store = EmojiRatioStore(file, maxEntries = 2, persistDelayMs = 0L, ioDispatcher = Dispatchers.Unconfined)
        store.put("u1", 2f)
        store.put("u2", 3f)
        // Touch u1 so u2 becomes least recently used.
        assertEquals(2f, store.get("u1"))
        store.put("u3", 4f)
        assertEquals(2f, store.get("u1"))
        assertNull(store.get("u2"))
        assertEquals(4f, store.get("u3"))

        store.flush()
        assertTrue(file.exists())
        store.clear()
        assertFalse(file.exists())
        assertNull(store.get("u1"))
        assertNull(store.get("u3"))
    }
}
