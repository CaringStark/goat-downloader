package dev.snag.app

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AppSettings(
    val themeMode: String = "system", // system | light | dark
    val defaultQuality: String = "best", // best | smallest
    val autoDownloadOnShare: Boolean = false,
    val dynamicColor: Boolean = false,
    val downloadFolder: String = Naming.DEFAULT_FOLDER,
    val fileNameTemplate: String = Naming.DEFAULT_TEMPLATE,
)

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("snag_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        AppSettings(
            themeMode = prefs.getString("theme_mode", "system") ?: "system",
            defaultQuality = prefs.getString("default_quality", "best") ?: "best",
            autoDownloadOnShare = prefs.getBoolean("auto_download_on_share", false),
            dynamicColor = prefs.getBoolean("dynamic_color", false),
            downloadFolder = prefs.getString("download_folder", Naming.DEFAULT_FOLDER)
                ?: Naming.DEFAULT_FOLDER,
            fileNameTemplate = prefs.getString("file_name_template", Naming.DEFAULT_TEMPLATE)
                ?: Naming.DEFAULT_TEMPLATE,
        ),
    )
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    fun setThemeMode(value: String) {
        prefs.edit().putString("theme_mode", value).apply()
        _state.update { it.copy(themeMode = value) }
    }

    fun setDefaultQuality(value: String) {
        prefs.edit().putString("default_quality", value).apply()
        _state.update { it.copy(defaultQuality = value) }
    }

    fun setAutoDownloadOnShare(value: Boolean) {
        prefs.edit().putBoolean("auto_download_on_share", value).apply()
        _state.update { it.copy(autoDownloadOnShare = value) }
    }

    fun setDynamicColor(value: Boolean) {
        prefs.edit().putBoolean("dynamic_color", value).apply()
        _state.update { it.copy(dynamicColor = value) }
    }

    fun setDownloadFolder(value: String) {
        prefs.edit().putString("download_folder", value).apply()
        _state.update { it.copy(downloadFolder = value) }
    }

    fun setFileNameTemplate(value: String) {
        prefs.edit().putString("file_name_template", value).apply()
        _state.update { it.copy(fileNameTemplate = value) }
    }
}
