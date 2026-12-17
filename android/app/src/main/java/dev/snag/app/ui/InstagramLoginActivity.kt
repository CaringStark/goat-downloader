package dev.snag.app.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.snag.app.auth.InstagramAuth
import kotlinx.coroutines.delay

/**
 * In-app Instagram sign-in. The login form is Instagram's own page in a WebView;
 * Snag only observes whether a session cookie appeared. No credential is read.
 */
class InstagramLoginActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithCutout()
        setContent {
            SnagAppTheme {
                var signedIn by remember { mutableStateOf(InstagramAuth.isSignedIn()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(900)
                        if (InstagramAuth.isSignedIn()) {
                            signedIn = true
                            finish()
                            break
                        }
                    }
                }
                InstagramLoginScreen(
                    signedIn = signedIn,
                    onDone = { finish() },
                    onBack = { finish() },
                )
            }
        }
    }
}

private fun isAllowedHost(url: String): Boolean {
    val host = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() ?: return false
    return host == "instagram.com" || host.endsWith(".instagram.com") ||
        host == "facebook.com" || host.endsWith(".facebook.com")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InstagramLoginScreen(signedIn: Boolean, onDone: () -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    val dark = isAppDark()
    SnagAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                SnagIconButton(
                    icon = SnagIcons.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    filled = false,
                )
                Text(
                    if (signedIn) "Signed in" else "Sign in to Instagram",
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDone) {
                    Text("Done", color = MaterialTheme.colorScheme.primary)
                }
            }

            GlassCard(
                shape = RoundedCornerShape(Radius.xl),
                fill = Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    ),
                ),
                border = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                contentPadding = PaddingValues(Space.lg),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            SnagIcons.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            "A secure Instagram sign-in, just for saving your public posts.",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        InfoLine("You sign in with Instagram's own page.")
                        InfoLine("We only use the session to fetch public content.")
                        InfoLine("Goat Downloader never sees or stores your password.")
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .glass(shape = RoundedCornerShape(Radius.xl), elevation = 10.dp),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(if (dark) 0xFF111111.toInt() else 0xFFFDFDFB.toInt())
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString =
                                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val url = request?.url?.toString() ?: return true
                                    return !isAllowedHost(url)
                                }
                            }
                            loadUrl(InstagramAuth.LOGIN_URL)
                        }
                    },
                )
            }
            Text(
                "No ads, no trackers, no analytics.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(Space.xs))
        }
    }
}

@Composable
private fun InfoLine(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            SnagIcons.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp),
        )
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
