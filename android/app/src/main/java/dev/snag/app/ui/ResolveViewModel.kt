package dev.snag.app.ui

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import dev.snag.app.SettingsRepository
import dev.snag.app.SnagApplication
import dev.snag.app.Naming
import dev.snag.app.userMessage
import dev.snag.app.download.DownloadWorker
import dev.snag.core.MediaItem
import dev.snag.core.MediaKind
import dev.snag.core.Platform
import dev.snag.core.ResolvedMedia
import dev.snag.core.parseInstagramHtml
import dev.snag.core.platformFor
import dev.snag.core.resolveUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONTokener
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DownloadUiState(
    val status: String, // queued | running | done | failed | cancelled
    val percent: Int = 0,
    val message: String? = null,
    val savedName: String? = null,
)

data class ResolveUiState(
    val input: String = "",
    val loading: Boolean = false,
    val result: ResolvedMedia? = null,
    val error: String? = null,
    val selectedIndex: Int = 0,
    val download: DownloadUiState? = null,
)

class ResolveViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(ResolveUiState())
    val state: StateFlow<ResolveUiState> = _state.asStateFlow()
    private val _openHome = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openHome = _openHome.asSharedFlow()
    private var monitoring = false

    fun onInputChange(value: String) {
        _state.update { it.copy(input = value, error = null) }
    }

    fun resolveFromSharedText(text: String) {
        _openHome.tryEmit(Unit)
        val link = extractLink(text) ?: text.trim()
        _state.update { it.copy(input = link) }
        resolve(link, autoDownload = true)
    }

    fun resolve(raw: String, autoDownload: Boolean = false) {
        val link = extractLink(raw) ?: raw.trim()
        if (link.isEmpty() || _state.value.loading) return
        _state.update { it.copy(input = link, loading = true, error = null, result = null) }
        viewModelScope.launch {
            try {
                val media = resolveMedia(link)
                val selected = pickDefaultIndex(media)
                _state.update {
                    it.copy(loading = false, result = media, error = null, selectedIndex = selected)
                }
                if (autoDownload && settings.state.value.autoDownloadOnShare) {
                    downloadSelected()
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, result = null, error = friendly(e))
                }
            }
        }
    }

    fun selectVariant(index: Int) {
        _state.update { it.copy(selectedIndex = index) }
    }

    fun downloadSelected() {
        val current = _state.value
        val media = current.result ?: return
        val item = media.items.getOrNull(current.selectedIndex) ?: return
        if (item.kind == MediaKind.HLS) return

        val isPhoto = item.kind == MediaKind.PHOTO
        val ext = if (isPhoto) "jpg" else "mp4"
        val mime = if (isPhoto) "image/jpeg" else "video/mp4"
        val name = buildFileName(media, item, ext)

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(
                workDataOf(
                    DownloadWorker.KEY_URL to item.url,
                    DownloadWorker.KEY_NAME to name,
                    DownloadWorker.KEY_MIME to mime,
                ),
            )
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .addTag(name)
            .build()

        WorkManager.getInstance(getApplication())
            .enqueueUniqueWork(DownloadWorker.UNIQUE_NAME, ExistingWorkPolicy.KEEP, request)
        _state.update { it.copy(download = DownloadUiState("queued", message = name)) }
        monitorDownload()
    }

    fun cancelDownload() {
        WorkManager.getInstance(getApplication()).cancelUniqueWork(DownloadWorker.UNIQUE_NAME)
    }

    fun dismissDownload() {
        _state.update { it.copy(download = null) }
    }

    private val settings: SettingsRepository
        get() = (getApplication() as SnagApplication).settings

    private fun pickDefaultIndex(media: ResolvedMedia): Int {
        if (settings.state.value.defaultQuality != "smallest") return 0
        val candidates = media.items.indices.filter { media.items[it].kind != MediaKind.HLS }
        return candidates.minByOrNull { media.items[it].sizeBytes?.toLong() ?: Long.MAX_VALUE } ?: 0
    }

    private suspend fun resolveMedia(link: String): ResolvedMedia {
        val platform = platformFor(link)
        return if (platform == Platform.INSTAGRAM) {
            // Instagram only serves media to browser-fingerprinted requests, so the
            // page is fetched by the system WebView and parsed by the Rust core.
            val html = fetchInstagramHtml(link)
            parseInstagramHtml(html)
        } else {
            resolveUrl(link)
        }
    }

    private suspend fun fetchInstagramHtml(url: String): String = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<String> { cont ->
            if ((getApplication<Application>().applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                WebView.setWebContentsDebuggingEnabled(true)
            }
            val webView = WebView(getApplication())
            val handler = Handler(Looper.getMainLooper())
            var completed = false

            fun finish(result: Result<String>) {
                if (completed) return
                completed = true
                handler.removeCallbacksAndMessages(null)
                runCatching { webView.stopLoading() }
                runCatching { webView.destroy() }
                result.fold(
                    onSuccess = { cont.resume(it) },
                    onFailure = { cont.resumeWithException(it) },
                )
            }

            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.settings.userAgentString =
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

            var polls = 0
            lateinit var poll: Runnable
            poll = Runnable {
                if (completed) return@Runnable
                webView.evaluateJavascript(
                    "(function(){return document.documentElement.outerHTML})()",
                ) { raw ->
                    if (completed) return@evaluateJavascript
                    val html = runCatching {
                        JSONTokener(raw ?: "").nextValue() as? String ?: ""
                    }.getOrDefault("")
                    val hasMedia = html.contains("xig_polaris_media") ||
                        html.contains("xig_fetch_media") ||
                        html.contains("xdt_api__v1__media__shortcode__web_info")
                    if (hasMedia) {
                        finish(Result.success(html))
                    } else {
                        polls += 1
                        if (polls >= 20) {
                            finish(
                                Result.failure(
                                    Exception("Instagram didn't return the post (it may be private or login-gated)"),
                                ),
                            )
                        } else {
                            handler.postDelayed(poll, 700)
                        }
                    }
                }
            }

            var pollingStarted = false
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                    if (completed || pollingStarted) return
                    pollingStarted = true
                    handler.postDelayed(poll, 1500)
                }
            }

            webView.loadUrl(url)
            handler.postDelayed(
                { finish(Result.failure(Exception("Timed out loading Instagram"))) },
                25000,
            )
            cont.invokeOnCancellation {
                handler.post {
                    if (!completed) {
                        completed = true
                        handler.removeCallbacksAndMessages(null)
                        runCatching { webView.stopLoading() }
                        runCatching { webView.destroy() }
                    }
                }
            }
        }
    }

    private fun monitorDownload() {
        if (monitoring) return
        monitoring = true
        viewModelScope.launch {
            WorkManager.getInstance(getApplication())
                .getWorkInfosForUniqueWorkFlow(DownloadWorker.UNIQUE_NAME)
                .collect { infos ->
                    val info = infos.maxByOrNull { it.id } ?: return@collect
                    val ui = when (info.state) {
                        WorkInfo.State.BLOCKED, WorkInfo.State.ENQUEUED ->
                            DownloadUiState("queued", message = "Waiting for network")

                        WorkInfo.State.RUNNING -> DownloadUiState(
                            "running",
                            info.progress.getInt("percent", 0),
                        )

                        WorkInfo.State.SUCCEEDED -> DownloadUiState(
                            "done",
                            100,
                            savedName = info.outputData.getString(DownloadWorker.KEY_SAVED_NAME),
                        )

                        WorkInfo.State.FAILED -> DownloadUiState(
                            "failed",
                            message = info.outputData.getString(DownloadWorker.KEY_ERROR)
                                ?: "Download failed",
                        )

                        WorkInfo.State.CANCELLED ->
                            DownloadUiState("cancelled", message = "Cancelled")
                    }
                    _state.update { it.copy(download = ui) }
                }
        }
    }

    private fun buildFileName(media: ResolvedMedia, item: MediaItem, ext: String): String {
        return Naming.buildFileName(
            settings.state.value.fileNameTemplate,
            media.platform.name.lowercase(),
            media.id,
            item.qualityLabel,
            media.authorHandle,
            media.title,
            ext,
        )
    }

    private fun extractLink(text: String): String? {
        val match = Regex("""https?://\S+""").find(text) ?: return null
        return match.value.trimEnd('.', ',', ')', ']', '"', '\'')
    }

    private fun friendly(error: Throwable): String {
        error.userMessage()?.let { return it }
        val m = error.message?.trim().orEmpty()
        return when {
            m.contains("unsupported link", true) -> "That link isn't supported yet."
            m.contains("no post found", true) -> "Couldn't find a post in that link."
            m.contains("not found or deleted", true) -> "That post was deleted or isn't available."
            m.contains("no downloadable media", true) -> "That post has no media to download."
            m.contains("rate limited", true) -> "Being rate-limited. Wait a minute and try again."
            m.contains("network error", true) -> "Couldn't reach the platform. Check your connection."
            m.contains("unexpected response", true) -> "The platform returned something unexpected."
            m.contains("in-app browser", true) -> "This platform needs the in-app browser."
            m.contains("login required", true) -> "Instagram didn't return the post (private or login-gated)."
            m.isNotEmpty() -> m
            else -> "Something went wrong."
        }
    }
}
