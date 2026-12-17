package dev.snag.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.snag.app.R

class PlayerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdgeWithCutout()
        val uri = intent.data
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Goat Downloader"
        if (uri == null) {
            finish()
            return
        }
        setContent {
            SnagAppTheme {
                PlayerScreen(uri = uri, title = title, onBack = { finish() })
            }
        }
    }

    companion object {
        const val EXTRA_TITLE = "title"
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, R.anim.player_exit)
    }
}
