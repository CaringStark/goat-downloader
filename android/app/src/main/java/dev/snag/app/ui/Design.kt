package dev.snag.app.ui

import androidx.compose.ui.unit.dp

/** Spacing scale shared by Snag screens (4 dp base). */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val huge = 40.dp
}

/** Corner radii from the Optimistic Glass token sheet. */
object Radius {
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 24.dp
    val xxl = 28.dp
    val pill = 50.dp
}

/** Accent used for saved/positive states. */
val SavedGreen = androidx.compose.ui.graphics.Color(0xFF2E9E5B)

/** Colour of the dark glass used over video. */
val PlayerGlass = androidx.compose.ui.graphics.Color(0xCC111111)
