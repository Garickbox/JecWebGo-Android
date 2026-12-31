package com.garickbox.jecwebgo.data.store

import com.garickbox.jecwebgo.data.download.DownloadRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadStateStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `encode and decode round trip preserves items`() {
        val items = listOf(
            PersistedDownload(
                id = "dl-1",
                request = DownloadRequest(
                    hash = "abc123",
                    fileIndex = 2,
                    fileName = "Movie.mkv",
                    title = "Movie",
                    magnet = "magnet:?xt=urn:btih:abc123",
                    totalBytes = 1024L,
                    relPath = "Movies/Movie.mkv"
                ),
                uri = "content://media/external/downloads/1",
                downloadedBytes = 512L,
                error = null
            )
        )

        val encoded = DownloadStateStore.encodeState(items)
        assertEquals(items, DownloadStateStore.decodeState(encoded))
    }

    @Test
    fun `decode blank string returns empty list`() {
        assertTrue(DownloadStateStore.decodeState("   ").isEmpty())
    }

    @Test
    fun `writeAtomic replaces target file and removes tmp`() {
        val dir = tempFolder.newFolder("state")
        val target = dir.resolve("downloads_state.json")
        val tmp = dir.resolve("downloads_state.json.tmp")
        target.writeText("old")

        DownloadStateStore.writeAtomic(target, tmp, "[{\"id\":\"1\"}]")

        assertEquals("[{\"id\":\"1\"}]", target.readText())
        assertFalse(tmp.exists())
    }
}
