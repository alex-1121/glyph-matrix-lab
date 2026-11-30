package com.sajenko.glyphtoys.toys

/**
 * "Compact" scrolling text: the seven-row [GlyphFont], on/off pixels only.
 *
 * The text is rendered into a wide bitmap that can be wider than 13 columns.
 * Each call to [nextFrame] returns the current 13x13 window into that bitmap and
 * advances the shared [ScrollCycle] by one pixel column: the text enters from the
 * right edge, leaves on the left, a blank frame is shown, then it wraps.
 *
 * Uppercase, lowercase, and descender glyphs share the same baseline on the 13-row display.
 */
class TextScroller(
    text: String,
    direction: ScrollDirection = ScrollDirection.LEFT,
) : TextFrameScroller {

    private val bitmap: Array<BooleanArray> = GlyphFont.buildTextBitmap(text)
    override val contentWidth: Int = if (bitmap.isNotEmpty()) bitmap[0].size else 0
    private val cycle = ScrollCycle(
        contentWidth = contentWidth,
        displaySize = DISPLAY_SIZE,
        direction = direction,
    )

    private val rowOffset: Int = BASELINE_ROW - GlyphFont.BASELINE_ROW

    override val hasFinishedCycle: Boolean
        get() = cycle.hasFinishedCycle

    override fun nextFrame(): PixelGrid {
        val frame = currentFrame()
        cycle.advance()
        return frame
    }

    override fun currentFrame(): PixelGrid {
        return frameAtOffset(cycle.offset)
    }

    override fun centeredFrame(): PixelGrid? {
        if (contentWidth > DISPLAY_SIZE) return null
        val left = (DISPLAY_SIZE - contentWidth) / 2
        return frameAtOffset(-left)
    }

    private fun frameAtOffset(offset: Int): PixelGrid {
        val grid = PixelGrid()
        for (row in 0 until GlyphFont.CHAR_HEIGHT) {
            val displayRow = row + rowOffset
            for (displayCol in 0 until DISPLAY_SIZE) {
                val bitmapCol = displayCol + offset
                if (bitmapCol in 0 until contentWidth && bitmap[row][bitmapCol]) {
                    grid.set(displayCol, displayRow)
                }
            }
        }
        return grid
    }

    override fun reset() = cycle.reset()

    companion object {
        const val DISPLAY_SIZE = 13
        const val BASELINE_ROW = 9
    }
}
