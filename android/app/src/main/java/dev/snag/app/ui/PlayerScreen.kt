package dev.snag.app.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(uri: Uri, title: String, onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val player = remember { ExoPlayer.Builder(context).build() }
    var muted by remember { mutableStateOf(false) }
    var looping by remember { mutableStateOf(false) }
    var playWhenReady by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(uri) {
        player.setMediaItem(Media3Item.fromUri(uri))
        player.prepare()
        player.playWhenReady = true
        onDispose { player.release() }
    }
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    LaunchedEffect(looping) {
        player.repeatMode = if (looping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }
    LaunchedEffect(player) {
        while (isActive) {
            playWhenReady = player.playWhenReady
            val d = player.duration
            durationMs = if (d == C.TIME_UNSET || d < 0L) 0L else d
            if (!scrubbing) positionMs = player.currentPosition.coerceAtLeast(0L)
            delay(250)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { player.playWhenReady = !player.playWhenReady },
                ),
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlayerIconButton(SnagIcons.ArrowBack, "Back", onBack)
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (!playWhenReady) {
            PlayerIconButton(
                icon = SnagIcons.PlayArrow,
                contentDescription = "Play",
                onClick = { player.playWhenReady = true },
                modifier = Modifier.align(Alignment.Center).size(76.dp),
                iconSize = 40.dp,
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(Radius.xxl))
                .background(PlayerGlass)
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(Radius.xxl))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    formatPlayerTime(if (scrubbing) scrubMs else positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.9f),
                )
                Slider(
                    value = (if (scrubbing) scrubMs else positionMs).toFloat()
                        .coerceIn(0f, maxOf(durationMs, 1L).toFloat()),
                    onValueChange = {
                        scrubbing = true
                        scrubMs = it.toLong()
                    },
                    onValueChangeFinished = {
                        player.seekTo(scrubMs)
                        positionMs = scrubMs
                        scrubbing = false
                    },
                    valueRange = 0f..maxOf(durationMs, 1L).toFloat(),
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color(0x33FFFFFF),
                    ),
                )
                Text(
                    formatPlayerTime(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.9f),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayerIconButton(
                    icon = if (muted) SnagIcons.VolumeOff else SnagIcons.VolumeUp,
                    contentDescription = if (muted) "Unmute" else "Mute",
                    onClick = { muted = !muted },
                )
                PlayerIconButton(
                    icon = SnagIcons.Repeat,
                    contentDescription = if (looping) "Loop on" else "Loop off",
                    onClick = { looping = !looping },
                    active = looping,
                )
                Spacer(Modifier.weight(1f))
                PlayerIconButton(
                    icon = SnagIcons.PhotoCamera,
                    contentDescription = "Save frame",
                    onClick = {
                        scope.launch {
                            val message = saveFrame(context, uri, player.currentPosition)
                            snackbar.showSnackbar(message)
                        }
                    },
                )
                PlayerIconButton(
                    icon = if (playWhenReady) SnagIcons.Pause else SnagIcons.PlayArrow,
                    contentDescription = if (playWhenReady) "Pause" else "Play",
                    onClick = { player.playWhenReady = !player.playWhenReady },
                )
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 176.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = Color(0xE6222222),
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
            )
        }
    }
}

@Composable
private fun PlayerIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 22.dp,
    active: Boolean = false,
) {
    val shape = CircleShape
    IconButton(
        onClick = onClick,
        modifier = modifier
            .clip(shape)
            .background(if (active) MaterialTheme.colorScheme.primary else Color(0x66000000))
            .border(1.dp, Color(0x33FFFFFF), shape),
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize),
        )
    }
}

private fun formatPlayerTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private suspend fun saveFrame(context: Context, uri: Uri, positionMs: Long): String =
    withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val frame = retriever.getFrameAtTime(
                positionMs * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            ) ?: return@withContext "Couldn't extract a frame"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "snag_frame_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Snag")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val out = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values,
            ) ?: return@withContext "Couldn't save frame"
            context.contentResolver.openOutputStream(out)?.use { stream ->
                frame.compress(Bitmap.CompressFormat.JPEG, 92, stream)
            }
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            context.contentResolver.update(out, done, null, null)
            "Frame saved to Pictures/Snag"
        } catch (e: Exception) {
            "Couldn't extract a frame"
        } finally {
            retriever.release()
        }
    }
