package dev.snag.app.ui

import android.app.Application
import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dev.snag.app.Naming
import dev.snag.app.SnagApplication
import dev.snag.app.download.DownloadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SavedItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val size: Long,
    val dateAdded: Long,
    val mime: String,
    val platform: String?,
)

data class LibraryUiState(
    val items: List<SavedItem> = emptyList(),
    val query: String = "",
    val filter: String = "all",
    val selection: Set<Long> = emptySet(),
    val loading: Boolean = true,
)

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    init {
        // Refresh the grid whenever a background download finishes while the tab is open.
        viewModelScope.launch {
            WorkManager.getInstance(getApplication())
                .getWorkInfosForUniqueWorkFlow(DownloadWorker.UNIQUE_NAME)
                .map { infos -> infos.maxByOrNull { it.id }?.state }
                .distinctUntilChanged()
                .collect { state ->
                    if (state == WorkInfo.State.SUCCEEDED ||
                        state == WorkInfo.State.FAILED ||
                        state == WorkInfo.State.CANCELLED
                    ) {
                        refresh()
                    }
                }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { loadItems() }
            _state.update { it.copy(items = items, loading = false) }
        }
    }

    private fun loadItems(): List<SavedItem> {
        val result = mutableListOf<SavedItem>()
        val folder = Naming.sanitizeFolder(
            (getApplication<Application>() as SnagApplication).settings.state.value.downloadFolder,
        )
        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.DATE_ADDED,
            MediaStore.Downloads.MIME_TYPE,
        )
        val selection = "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("Download/$folder%")
        getApplication<Application>().contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            args,
            "${MediaStore.Downloads.DATE_ADDED} DESC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val name = cursor.getString(1) ?: continue
                val size = cursor.getLong(2)
                val date = cursor.getLong(3)
                val mime = cursor.getString(4) ?: ""
                val platform = if (name.contains('_')) name.substringBefore('_') else null
                result += SavedItem(
                    id = id,
                    uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id),
                    name = name,
                    size = size,
                    dateAdded = date,
                    mime = mime,
                    platform = platform,
                )
            }
        }
        return result
    }

    fun onQuery(value: String) {
        _state.update { it.copy(query = value) }
    }

    fun onFilter(value: String) {
        _state.update { it.copy(filter = value) }
    }

    fun toggleSelect(id: Long) {
        _state.update { s ->
            s.copy(selection = if (id in s.selection) s.selection - id else s.selection + id)
        }
    }

    fun clearSelection() {
        _state.update { it.copy(selection = emptySet()) }
    }

    fun deleteSelected() {
        val current = _state.value
        val targets = current.items.filter { it.id in current.selection }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                targets.forEach { item ->
                    runCatching {
                        getApplication<Application>().contentResolver.delete(item.uri, null, null)
                    }
                }
            }
            _state.update { it.copy(selection = emptySet()) }
            refresh()
        }
    }
}
