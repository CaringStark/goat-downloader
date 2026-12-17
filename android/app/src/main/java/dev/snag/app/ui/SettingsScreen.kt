package dev.snag.app.ui

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.snag.app.Naming
import dev.snag.app.SnagApplication
import dev.snag.app.BuildConfig
import dev.snag.app.auth.InstagramAuth
import dev.snag.core.coreVersion

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as SnagApplication
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var signedIn by remember { mutableStateOf(InstagramAuth.isSignedIn()) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { signedIn = InstagramAuth.isSignedIn() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) signedIn = InstagramAuth.isSignedIn()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        Column(Modifier.padding(top = Space.md)) {
            Text("Settings", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Make it yours.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Appearance
        GlassCard(shape = RoundedCornerShape(Radius.xl)) {
            SectionTitle(SnagIcons.Palette, "Appearance")
            Spacer(Modifier.height(Space.md))
            SegmentedControl(
                options = listOf("system" to "System", "light" to "Light", "dark" to "Dark"),
                selected = settings.themeMode,
                onSelect = app.settings::setThemeMode,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Spacer(Modifier.height(Space.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Use wallpaper colours", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Material You palette from your wallpaper",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.dynamicColor,
                        onCheckedChange = { app.settings.setDynamicColor(it) },
                        modifier = Modifier.semantics { contentDescription = "Use wallpaper colours" },
                    )
                }
            }
        }

        // Downloads
        GlassCard(shape = RoundedCornerShape(Radius.xl)) {
            SectionTitle(SnagIcons.Download, "Downloads")
            Spacer(Modifier.height(Space.md))
            Text(
                "Default quality",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.xs))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                SnagChip("Best", settings.defaultQuality == "best") {
                    app.settings.setDefaultQuality("best")
                }
                SnagChip("Smallest", settings.defaultQuality == "smallest") {
                    app.settings.setDefaultQuality("smallest")
                }
            }
            Spacer(Modifier.height(Space.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Auto-download on share", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Start downloading as soon as a link is shared",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = settings.autoDownloadOnShare,
                    onCheckedChange = { app.settings.setAutoDownloadOnShare(it) },
                    modifier = Modifier.semantics { contentDescription = "Auto-download on share" },
                )
            }
            Spacer(Modifier.height(Space.md))
            GlassTextField(
                value = settings.downloadFolder,
                onValueChange = app.settings::setDownloadFolder,
                label = "Subfolder in Downloads",
                supporting = "Downloads/${Naming.sanitizeFolder(settings.downloadFolder)}",
            )
            Spacer(Modifier.height(Space.xs))
            GlassTextField(
                value = settings.fileNameTemplate,
                onValueChange = app.settings::setFileNameTemplate,
                label = "File name template",
                supporting = "Tokens: {platform} {id} {quality} {author} {title} {ext}",
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "One download at a time; queued jobs start next.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    app.settings.setDownloadFolder(Naming.DEFAULT_FOLDER)
                    app.settings.setFileNameTemplate(Naming.DEFAULT_TEMPLATE)
                }) {
                    Text("Reset", color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Instagram
        GlassCard(shape = RoundedCornerShape(Radius.xl)) {
            SectionTitle(SnagIcons.Lock, "Instagram")
            Spacer(Modifier.height(Space.md))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (signedIn) SavedGreen else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        ),
                )
                Text(
                    if (signedIn) "Signed in" else "Not signed in",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.height(Space.sm))
            Text(
                "Instagram only serves some posts to signed-in browsers. Signing in happens on " +
                    "Instagram's own page; Goat Downloader never sees or stores your password. It keeps the " +
                    "session cookie in the app until you sign out or Instagram expires it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.md))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SnagPrimaryButton(
                    text = if (signedIn) "Open Instagram" else "Sign in to Instagram",
                    onClick = {
                        launcher.launch(Intent(context, InstagramLoginActivity::class.java))
                    },
                    modifier = Modifier.weight(1f),
                )
                if (signedIn) {
                    SnagSecondaryButton(
                        text = "Sign out",
                        onClick = {
                            InstagramAuth.signOut()
                            signedIn = false
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Storage + About
        GlassCard(shape = RoundedCornerShape(Radius.xl)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Icon(
                    SnagIcons.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text("Storage", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Saves to Downloads/${Naming.sanitizeFolder(settings.downloadFolder)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(Space.md))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
            Spacer(Modifier.height(Space.md))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Icon(
                    SnagIcons.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text("About", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Goat Downloader ${BuildConfig.VERSION_NAME} · ${coreVersion()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(130.dp))
    }
}
