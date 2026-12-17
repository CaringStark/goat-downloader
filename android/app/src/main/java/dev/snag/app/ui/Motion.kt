package dev.snag.app.ui

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset

/** System animation scale (0 when the user has animations turned off). */
@Composable
fun motionScale(): Float {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
    }
}

/** A duration that becomes 0 when system animations are disabled. */
fun scaledDuration(ms: Int, scale: Float): Int =
    (ms * scale).toInt().coerceAtLeast(0)

/** Preview sheet spring: stiffness 420, damping ratio 0.83 (~damping 34) or instant. */
fun sheetSpec(scale: Float): FiniteAnimationSpec<IntOffset> =
    if (scale <= 0f) tween(0) else spring(dampingRatio = 0.83f, stiffness = 420f)
