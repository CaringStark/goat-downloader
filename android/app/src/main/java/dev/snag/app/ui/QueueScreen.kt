package dev.snag.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkInfo
import dev.snag.app.Naming
import dev.snag.app.SnagApplication

@Composable
fun QueueScreen(vm: QueueViewModel = viewModel()) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val settings by (context.applicationContext as SnagApplication).settings.state.collectAsStateWithLifecycle()
    val folder = Naming.sanitizeFolder(settings.downloadFolder)
    var filter by remember { mutableStateOf("all") }

    val running = entries.count { it.state == WorkInfo.State.RUNNING }
    val waiting = entries.count { it.state == WorkInfo.State.ENQUEUED }
    val active = running + waiting > 0
    val filtered = when (filter) {
        "downloading" -> entries.filter { it.state == WorkInfo.State.RUNNING }
        "waiting" -> entries.filter { it.state == WorkInfo.State.ENQUEUED }
        else -> entries
    }

    Column(Modifier.fillMaxSize().padding(horizontal = Space.xl)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Space.md, bottom = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Queue", style = MaterialTheme.typography.headlineLarge)
                Text(
                    if (entries.isEmpty()) {
                        "No downloads yet"
                    } else {
                        "${entries.size} ${if (entries.size == 1) "item" else "items"}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (active) {
                SnagIconButton(
                    icon = SnagIcons.Close,
                    contentDescription = "Cancel all downloads",
                    onClick = vm::cancel,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
        Row(
            modifier = Modifier.padding(vertical = Space.md),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            SnagChip("All ${entries.size}", filter == "all") { filter = "all" }
            SnagChip("Downloading $running", filter == "downloading") { filter = "downloading" }
            SnagChip("Waiting $waiting", filter == "waiting") { filter = "waiting" }
        }
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.padding(bottom = 80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            SnagIcons.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Text(
                        if (entries.isEmpty()) "Nothing downloading" else "Nothing here",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "Start a download from Home and it shows up here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(Space.md),
                contentPadding = PaddingValues(bottom = 140.dp),
            ) {
                items(filtered.asReversed(), key = { it.id }) { entry ->
                    QueueCard(entry, folder)
                }
            }
        }
    }
}

@Composable
private fun QueueCard(entry: QueueEntry, folder: String) {
    GlassCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    when (entry.state) {
                        WorkInfo.State.SUCCEEDED -> SnagIcons.CheckCircle
                        WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> SnagIcons.ErrorOutline
                        else -> SnagIcons.Download
                    },
                    contentDescription = null,
                    tint = when (entry.state) {
                        WorkInfo.State.SUCCEEDED -> SavedGreen
                        WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    statusLine(entry, folder),
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor(entry),
                )
                if (entry.state == WorkInfo.State.RUNNING) {
                    val animated by animateFloatAsState(
                        targetValue = entry.percent.coerceIn(0, 100) / 100f,
                        animationSpec = tween(250),
                        label = "queueProgress",
                    )
                    Spacer(Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { animated },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(Radius.pill)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    )
                }
            }
            when (entry.state) {
                WorkInfo.State.RUNNING -> Text(
                    "${entry.percent.coerceAtLeast(0)}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                WorkInfo.State.ENQUEUED -> CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )

                WorkInfo.State.SUCCEEDED -> Icon(
                    SnagIcons.CheckCircle,
                    contentDescription = "Saved",
                    tint = SavedGreen,
                    modifier = Modifier.size(22.dp),
                )

                WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> Icon(
                    SnagIcons.ErrorOutline,
                    contentDescription = "Stopped",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp),
                )

                else -> {}
            }
        }
    }
}

private fun statusLine(entry: QueueEntry, folder: String): String = when (entry.state) {
    WorkInfo.State.ENQUEUED -> "Waiting…"
    WorkInfo.State.RUNNING -> "Downloading"
    WorkInfo.State.SUCCEEDED -> entry.savedBytes?.let { "Saved · ${formatBytes(it)}" }
        ?: "Saved to Downloads/$folder"

    WorkInfo.State.FAILED -> entry.error ?: "Download failed"
    WorkInfo.State.CANCELLED -> "Cancelled"
    WorkInfo.State.BLOCKED -> "Blocked"
    else -> ""
}

@Composable
private fun statusColor(entry: QueueEntry): Color = when (entry.state) {
    WorkInfo.State.FAILED -> MaterialTheme.colorScheme.error
    WorkInfo.State.SUCCEEDED -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}
