package dev.snag.app.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import dev.snag.app.Naming
import dev.snag.app.R
import dev.snag.app.SnagApplication

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(vm: LibraryViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val app = context.applicationContext as SnagApplication
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val folder = Naming.sanitizeFolder(settings.downloadFolder)

    LaunchedEffect(Unit) { vm.refresh() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val query = state.query.trim()
    val items = state.items.filter { item ->
        val matchesQuery = query.isEmpty() || item.name.contains(query, ignoreCase = true)
        val matchesFilter = when (state.filter) {
            "video" -> item.mime.startsWith("video/")
            "photo" -> item.mime.startsWith("image/")
            else -> true
        }
        matchesQuery && matchesFilter
    }
    val totalSize = state.items.sumOf { it.size }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = Space.xl)) {
            Column(Modifier.padding(top = Space.md)) {
                Text("Library", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "${state.items.size} ${if (state.items.size == 1) "item" else "items"} · ${formatBytes(totalSize)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(Space.md))
            GlassCard(
                shape = RoundedCornerShape(Radius.xl),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            ) {
                val trailing: (@Composable () -> Unit)? = if (state.query.isNotEmpty()) {
                    {
                        IconButton(onClick = { vm.onQuery("") }) {
                            Icon(
                                SnagIcons.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    null
                }
                GlassTextField(
                    value = state.query,
                    onValueChange = vm::onQuery,
                    placeholder = "Search your media…",
                    leadingIcon = SnagIcons.Search,
                    trailing = trailing,
                )
            }
            Spacer(Modifier.height(Space.xs))
            Row(
                modifier = Modifier.padding(vertical = Space.sm),
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                SnagChip("All", state.filter == "all") { vm.onFilter("all") }
                SnagChip("Videos", state.filter == "video") { vm.onFilter("video") }
                SnagChip("Photos", state.filter == "photo") { vm.onFilter("photo") }
            }

            when {
                state.loading -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }

                items.isEmpty() -> LibraryEmpty(query = query, filter = state.filter, folder = folder)

                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                    contentPadding = PaddingValues(top = Space.xs, bottom = 140.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        LibraryCard(
                            item = item,
                            selected = item.id in state.selection,
                            onClick = {
                                if (state.selection.isEmpty()) {
                                    openPlayer(context, item)
                                } else {
                                    vm.toggleSelect(item.id)
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.toggleSelect(item.id)
                            },
                        )
                    }
                }
            }
        }

        val selected = state.items.filter { it.id in state.selection }
        if (selected.isNotEmpty()) {
            SelectionBar(
                count = selected.size,
                onShare = { shareItems(context, selected) },
                onDelete = { vm.deleteSelected() },
                onClear = vm::clearSelection,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = Space.lg, end = Space.lg, bottom = 112.dp),
            )
        }
    }
}

@Composable
private fun LibraryEmpty(query: String, filter: String, folder: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        GlassCard(
            shape = RoundedCornerShape(Radius.xl),
            contentPadding = PaddingValues(24.dp),
            modifier = Modifier.padding(bottom = 80.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        SnagIcons.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(
                    when {
                        query.isNotEmpty() -> "No matches"
                        filter == "photo" -> "No photos yet"
                        filter == "video" -> "No videos yet"
                        else -> "Nothing saved yet"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Downloads land in Downloads/$folder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryCard(
    item: SavedItem,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Radius.xl)
    val border = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    } else {
        glassBorderColor()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .glass(shape = shape, elevation = 8.dp, border = border)
            .semantics(mergeDescendants = true) {}
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(8.dp),
    ) {
        Box {
            AsyncImage(
                model = item.uri,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(Radius.md))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            if (item.mime.startsWith("video/")) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        SnagIcons.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(Space.sm))
        Text(
            item.name,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOfNotNull(
                formatBytes(item.size),
                item.platform?.uppercase(),
                formatDate(item.dateAdded),
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .glass(shape = RoundedCornerShape(Radius.pill), elevation = 16.dp)
            .padding(horizontal = Space.lg, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Text(
            "$count selected",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        SnagIconButton(SnagIcons.Share, "Share selected", onShare, filled = false)
        SnagIconButton(
            SnagIcons.Delete,
            "Delete selected",
            onDelete,
            tint = MaterialTheme.colorScheme.error,
            filled = false,
        )
        SnagIconButton(SnagIcons.Close, "Clear selection", onClear, filled = false)
    }
}

private fun openPlayer(context: Context, item: SavedItem) {
    val intent = Intent(context, PlayerActivity::class.java)
        .setData(item.uri)
        .putExtra(PlayerActivity.EXTRA_TITLE, item.name)
    context.startActivity(intent)
    (context as? Activity)?.overridePendingTransition(R.anim.player_enter, android.R.anim.fade_out)
}

private fun shareItems(context: Context, items: List<SavedItem>) {
    if (items.isEmpty()) return
    val uris = ArrayList<Uri>(items.map { it.uri })
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = items.first().mime.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uris.first())
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, "Share"))
}
