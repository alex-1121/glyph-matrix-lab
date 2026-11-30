package com.sajenko.glyphtoys.toys

import kotlin.math.abs
import kotlin.math.roundToInt

object NTypeFontLayout {
    fun fitSizeToBaseline(
        requestedSize: Float,
        ascent: Float,
        descent: Float,
        baseline: Int,
        viewHeight: Int,
        maxTextHeight: Int = viewHeight,
        padding: Int = 1,
    ): Float {
        require(requestedSize > 0f)
        require(baseline in 1 until viewHeight)
        require(maxTextHeight > 0)
        require(padding >= 0)
        val availableAscent = baseline - padding
        val availableDescent = viewHeight - padding - baseline
        require(availableAscent > 0 && availableDescent > 0)
        val ascentScale = availableAscent / abs(ascent)
        val descentScale = if (descent > 0f) availableDescent / descent else 1f
        val lineHeight = descent - ascent
        val lineHeightScale = if (lineHeight > maxTextHeight) maxTextHeight / lineHeight else 1f
        return requestedSize * minOf(1f, ascentScale, descentScale, lineHeightScale)
    }

    fun baselineYOffset(viewHeight: Int, baseline: Int, ascent: Float, descent: Float): Int {
        require(viewHeight > 0)
        require(baseline in 1 until viewHeight)
        val fontHeight = abs(ascent)
        val initialBaseline = (viewHeight + fontHeight) / 2f
        val baselineBeforeOffset = if (initialBaseline + descent >= viewHeight) {
            viewHeight - descent
        } else {
            initialBaseline
        }
        return (baseline - baselineBeforeOffset).roundToInt()
    }
}
