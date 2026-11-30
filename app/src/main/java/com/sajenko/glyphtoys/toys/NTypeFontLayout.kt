package com.sajenko.glyphtoys.toys

import kotlin.math.abs
import kotlin.math.roundToInt

object NTypeFontLayout {
    fun fitSizeToHeight(
        requestedSize: Float,
        ascent: Float,
        descent: Float,
        maxHeight: Int,
    ): Float {
        require(requestedSize > 0f)
        require(maxHeight > 0)
        val lineHeight = descent - ascent
        if (lineHeight <= maxHeight) return requestedSize
        return requestedSize * maxHeight / lineHeight
    }

    fun centeredYOffset(viewHeight: Int, ascent: Float, descent: Float): Int {
        require(viewHeight > 0)
        val fontHeight = abs(ascent)
        val centeredBaseline = (viewHeight + fontHeight) / 2f
        val baselineBeforeOffset = if (centeredBaseline + descent >= viewHeight) {
            viewHeight - descent
        } else {
            centeredBaseline
        }
        val centeredBaselineTarget =
            (viewHeight - (descent - ascent)) / 2f - ascent
        return (centeredBaselineTarget - baselineBeforeOffset).roundToInt()
    }
}
