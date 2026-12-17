package dev.snag.app

import dev.snag.core.DownloadException
import dev.snag.core.ExtractException

fun Throwable.userMessage(): String? = when (this) {
    is ExtractException.UnsupportedLink -> "That link isn't supported yet."
    is ExtractException.NoPostId -> "Couldn't find a post in that link."
    is ExtractException.NotFound -> "That post was deleted or isn't available."
    is ExtractException.NoMedia -> "That post has no media to download."
    is ExtractException.RateLimited -> "Being rate-limited. Wait a minute and try again."
    is ExtractException.Network -> "Couldn't reach the platform. Check your connection."
    is ExtractException.UnexpectedResponse -> "The platform returned something unexpected."
    is ExtractException.BrowserRequired -> "This platform needs the in-app browser."
    is ExtractException.LoginRequired -> "Instagram didn't return the post (private or login-gated)."
    is DownloadException.InvalidUrl -> "The download link is invalid."
    is DownloadException.Network -> "Couldn't reach the server. Check your connection."
    is DownloadException.Http -> "The server rejected the download."
    is DownloadException.Io -> "Couldn't save the file to Downloads."
    is DownloadException.Cancelled -> "Cancelled"
    else -> null
}
