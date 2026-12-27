package com.example.ui.glass

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.glass.morph.LiquidShape

/**
 * Placeholder for Square's frame-rate governor. Agent Studio keeps every
 * surface at full quality; the fields exist so the vendored glass engine
 * compiles and behaves like the upstream defaults.
 */
object FrameRate {
    var diag: String = ""
    var glassLite: Boolean = false
    var liteEnabled: Boolean = false
    var freezeAll: Boolean = false
    var pageTravel: Boolean = false
    var travelScale: Float = 1f
    var stills: Int = 0
    var pagePictures: Boolean = false
    var stillsGeneration: Int = 0
}

/** Whether a tab transition is in flight; keeps bar captures steady. */
object TabMotion {
    var moving by mutableStateOf(false)
}

/** A blend group's combined outline; agent studio draws members separately. */
class GlassGroupFrame(
    val shapes: List<LiquidShape>,
    val blendPx: Float,
    val touch: GlassTouch?,
)
