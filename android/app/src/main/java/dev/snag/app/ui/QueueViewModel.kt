package dev.snag.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dev.snag.app.download.DownloadWorker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class QueueEntry(
    val id: String,
    val name: String,
    val state: WorkInfo.State,
    val percent: Int,
    val savedName: String?,
    val error: String?,
    val savedBytes: Long? = null,
)

class QueueViewModel(app: Application) : AndroidViewModel(app) {
    val entries: StateFlow<List<QueueEntry>> =
        WorkManager.getInstance(app)
            .getWorkInfosForUniqueWorkFlow(DownloadWorker.UNIQUE_NAME)
            .map { infos ->
                infos.map { info ->
                    QueueEntry(
                        id = info.id.toString(),
                        name = info.tags.firstOrNull {
                            it != DownloadWorker.UNIQUE_NAME && !it.startsWith("dev.snag.app")
                        } ?: "Download",
                        state = info.state,
                        percent = info.progress.getInt("percent", -1),
                        savedName = info.outputData.getString(DownloadWorker.KEY_SAVED_NAME),
                        error = info.outputData.getString(DownloadWorker.KEY_ERROR),
                        savedBytes = info.outputData.getLong("bytes", 0L).takeIf { it > 0L },
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun cancel() {
        WorkManager.getInstance(getApplication()).cancelUniqueWork(DownloadWorker.UNIQUE_NAME)
    }
}
