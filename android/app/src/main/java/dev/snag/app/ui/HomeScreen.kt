package dev.snag.app.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.snag.app.Naming
import dev.snag.app.SnagApplication
import dev.snag.core.MediaItem
import dev.snag.core.MediaKind
import dev.snag.core.ResolvedMedia
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(state: ResolveUiState, vm: ResolveViewModel) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val app = context.applicationContext as SnagApplication
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val folder = Naming.sanitizeFolder(settings.downloadFolder)
    val scale = motionScale()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Space.xl,
                end = Space.xl,
                top = Space.md,
                bottom = 140.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            item(key = "header") { HomeHeader() }
            item(key = "input") { LinkInput(state, vm, snackbar, scope) }

            if (state.loading) {
                item(key = "loading") { HomeLoadingCard() }
            }

            state.error?.let { message ->
                item(key = "error") {
                    HomeErrorCard(
                        message = message,
                        onSignIn = if (message.contains("login-gated", ignoreCase = true)) {
                            {
                                context.startActivity(
                                    Intent(context, InstagramLoginActivity::class.java),
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }

            item(key = "preview") {
                AnimatedContent(
                    targetState = state.result,
                    transitionSpec = {
                        if (targetState != null) {
                            val spec: FiniteAnimationSpec<IntOffset> = sheetSpec(scale)
                            (fadeIn(tween(scaledDuration(220, scale))) +
                                slideInVertically(animationSpec = spec) { it / 5 }) togetherWith
                                fadeOut(tween(scaledDuration(120, scale)))
                        } else {
                            fadeIn(tween(scaledDuration(160, scale))) togetherWith
                                fadeOut(tween(scaledDuration(140, scale)))
                        }
                    },
                    label = "previewSheet",
                ) { media ->
                    if (media == null) {
                        Box(Modifier.fillMaxWidth())
                    } else {
                        PreviewSheet(
                            state = state,
                            media = media,
                            vm = vm,
                            folder = folder,
                            scale = scale,
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = Space.lg, end = Space.lg, bottom = 110.dp),
        )
    }
}

@Composable
private fun HomeHeader() {
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .shadow(
                        elevation = 8.dp,
                        shape = RoundedCornerShape(14.dp),
                        ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(SnagIcons.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Text("Goat Downloader", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Text("Save from X and Instagram.", style = MaterialTheme.typography.displaySmall)
        Text(
            "Paste a link or share from the app.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LinkInput(
    state: ResolveUiState,
    vm: ResolveViewModel,
    snackbar: SnackbarHostState,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    val context = LocalContext.current
    val trailing: (@Composable () -> Unit)? = if (state.input.isNotEmpty()) {
        {
            IconButton(onClick = { vm.onInputChange("") }) {
                Icon(
                    SnagIcons.Close,
                    contentDescription = "Clear link",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    } else {
        null
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        GlassCard(
            shape = RoundedCornerShape(Radius.xl),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
        ) {
            GlassTextField(
                value = state.input,
                onValueChange = vm::onInputChange,
                placeholder = "Paste a link…",
                leadingIcon = SnagIcons.Link,
                trailing = trailing,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { vm.resolve(state.input) }),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SnagSecondaryButton(
                text = "Paste",
                icon = SnagIcons.ContentPaste,
                onClick = {
                    val clip = readClipboard(context)
                    if (clip.isNullOrBlank()) {
                        scope.launch { snackbar.showSnackbar("Clipboard is empty") }
                    } else {
                        vm.onInputChange(clip)
                        vm.resolve(clip)
                    }
                },
                modifier = Modifier.weight(1f),
            )
            SnagPrimaryButton(
                text = if (state.loading) "Resolving…" else "Resolve",
                icon = if (state.loading) null else SnagIcons.ArrowForward,
                loading = state.loading,
                enabled = state.input.isNotBlank() && !state.loading,
                onClick = { vm.resolve(state.input) },
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}

@Composable
private fun HomeLoadingCard() {
    GlassCard(
        shape = RoundedCornerShape(Radius.xl),
        contentPadding = PaddingValues(Space.lg),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Resolving link…", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Fetching variants and file sizes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HomeErrorCard(message: String, onSignIn: (() -> Unit)?) {
    GlassCard(
        shape = RoundedCornerShape(Radius.xl),
        fill = Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
            ),
        ),
        border = MaterialTheme.colorScheme.error.copy(alpha = 0.25f),
        contentPadding = PaddingValues(Space.lg),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                SnagIcons.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(22.dp),
            )
            Text(
                message,
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
        if (onSignIn != null) {
            Spacer(Modifier.height(Space.sm))
            SnagPrimaryButton(
                text = "Sign in to Instagram",
                onClick = onSignIn,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PreviewSheet(
    state: ResolveUiState,
    media: ResolvedMedia,
    vm: ResolveViewModel,
    folder: String,
    scale: Float,
) {
    val chosen = media.items.getOrNull(state.selectedIndex)
    val hls = chosen?.kind == MediaKind.HLS
    val label = when {
        hls -> "HLS not supported yet"
        chosen == null -> "Download"
        else -> {
            val detail = chosen.sizeBytes?.let { formatBytes(it.toLong()) }
                ?: chosen.qualityLabel
                ?: chosen.kind.name.lowercase()
            "Download ($detail)"
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        GlassCard(
            shape = RoundedCornerShape(Radius.xl),
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box {
                    AsyncImage(
                        model = media.thumbnail ?: media.authorAvatar,
                        contentDescription = "Preview image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(104.dp)
                            .clip(RoundedCornerShape(Radius.lg))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    media.durationMs?.let { ms ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC111111))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                formatDuration(ms),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        media.authorName.ifBlank { "Unknown" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (media.authorHandle.isNotBlank()) {
                        Text(
                            "@${media.authorHandle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (media.title.isNotBlank()) {
                        Text(
                            media.title,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        media.items.forEachIndexed { index, item ->
            StaggeredAppear(index) {
                VariantRow(
                    item = item,
                    selected = index == state.selectedIndex,
                    onClick = { vm.selectVariant(index) },
                )
            }
        }
        SnagPrimaryButton(
            text = label,
            icon = SnagIcons.Download,
            enabled = chosen != null && !hls &&
                state.download?.status != "running" &&
                state.download?.status != "queued",
            onClick = { vm.downloadSelected() },
            modifier = Modifier.fillMaxWidth(),
        )
        state.download?.let { download ->
            DownloadCard(
                download = download,
                folder = folder,
                onCancel = vm::cancelDownload,
                onDismiss = vm::dismissDownload,
            )
        }
        Text(
            "Source: ${media.sourceUrl}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StaggeredAppear(index: Int, content: @Composable () -> Unit) {
    val scale = motionScale()
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(if (scale <= 0f) 0L else (index * 60).coerceAtMost(240).toLong())
        visible = true
    }
    val enter: EnterTransition = if (scale <= 0f) {
        EnterTransition.None
    } else {
        fadeIn(tween(scaledDuration(220, scale))) +
            slideInVertically(tween(scaledDuration(220, scale))) { it / 10 }
    }
    AnimatedVisibility(visible = visible, enter = enter) { content() }
}

@Composable
private fun VariantRow(item: MediaItem, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(Radius.lg)
    val border = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        glassBorderColor()
    }
    val fill = if (selected) {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f),
            ),
        )
    } else {
        glassFillBrush()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .glass(
                shape = shape,
                elevation = if (selected) 10.dp else 6.dp,
                fill = fill,
                border = border,
            )
            .semantics(mergeDescendants = true) {}
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .border(
                    2.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    CircleShape,
                )
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onPrimary),
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                qualityText(item),
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                metaText(item),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun qualityText(item: MediaItem): String = when (item.kind) {
    MediaKind.VIDEO -> item.qualityLabel ?: "Video"
    MediaKind.GIF -> "GIF · ${item.qualityLabel ?: "mp4"}"
    MediaKind.HLS -> "Stream · HLS"
    MediaKind.PHOTO -> {
        val dims = item.width?.let { w -> item.height?.let { h -> " · ${w}×${h}" } } ?: ""
        "Photo$dims"
    }
    MediaKind.AUDIO -> "Audio"
}

private fun metaText(item: MediaItem): String {
    val parts = buildList {
        if (item.width != null && item.height != null) add("${item.width}×${item.height}")
        item.sizeBytes?.let { add(formatBytes(it.toLong())) }
        item.container?.let { add(it.uppercase()) }
        if (item.sizeBytes == null) item.bitrate?.let { add("${it / 1000uL} kbps") }
        item.durationMs?.let { add(formatDuration(it)) }
    }
    return parts.joinToString(" · ")
}

private fun formatDuration(ms: ULong): String {
    val totalSeconds = (ms.toLong() / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes > 0) "%d:%02d".format(minutes, seconds) else "%ds".format(seconds)
}

private fun readClipboard(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context).toString().trim().takeIf { it.isNotEmpty() }
}
