package dev.snag.app.ui

import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge

/**
 * Edge-to-edge plus draw-into-the-cutout, so content can use the full display.
 * Screens then apply WindowInsets.safeDrawing to keep controls clear of the notch,
 * status bar and gesture bar.
 */
fun ComponentActivity.enableEdgeToEdgeWithCutout() {
    enableEdgeToEdge()
    val attrs = window.attributes
    attrs.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    } else {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
    window.attributes = attrs
}
