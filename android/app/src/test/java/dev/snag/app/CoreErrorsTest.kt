package dev.snag.app

import dev.snag.core.DownloadException
import dev.snag.core.ExtractException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoreErrorsTest {
    @Test
    fun extractExceptionsMapToSpecificMessages() {
        assertEquals("That link isn't supported yet.", ExtractException.UnsupportedLink().userMessage())
        assertEquals("Couldn't find a post in that link.", ExtractException.NoPostId().userMessage())
        assertEquals("That post was deleted or isn't available.", ExtractException.NotFound().userMessage())
        assertEquals("That post has no media to download.", ExtractException.NoMedia().userMessage())
        assertEquals(
            "Being rate-limited. Wait a minute and try again.",
            ExtractException.RateLimited().userMessage(),
        )
        assertEquals(
            "Couldn't reach the platform. Check your connection.",
            ExtractException.Network().userMessage(),
        )
        assertEquals(
            "The platform returned something unexpected.",
            ExtractException.UnexpectedResponse().userMessage(),
        )
        assertEquals("This platform needs the in-app browser.", ExtractException.BrowserRequired().userMessage())
        assertEquals(
            "Instagram didn't return the post (private or login-gated).",
            ExtractException.LoginRequired().userMessage(),
        )
    }

    @Test
    fun downloadExceptionsMapToSpecificMessages() {
        assertEquals("The download link is invalid.", DownloadException.InvalidUrl().userMessage())
        assertEquals("Couldn't reach the server. Check your connection.", DownloadException.Network().userMessage())
        assertEquals("The server rejected the download.", DownloadException.Http().userMessage())
        assertEquals("Couldn't save the file to Downloads.", DownloadException.Io().userMessage())
        assertEquals("Cancelled", DownloadException.Cancelled().userMessage())
    }

    @Test
    fun unknownErrorsFallBackToNull() {
        assertNull(RuntimeException("boom").userMessage())
    }
}
