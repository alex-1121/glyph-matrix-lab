package com.sajenko.glyphtoys.toys

/**
 * Scroll offset state machine shared by [TextFrameScroller] implementations.
 *
 * [offset] is the content column shown in display column 0. It begins with the content
 * fully beyond the edge opposite the travel direction, advances by one pixel per call,
 * shows a fully exited blank frame, then wraps and sets [hasFinishedCycle].
 */
class ScrollCycle(
    private val contentWidth: Int,
    private val displaySize: Int = PixelGrid().size,
    private val direction: ScrollDirection = ScrollDirection.LEFT,
) {
    var offset: Int = startOffset
        private set

    var hasFinishedCycle: Boolean = false
        private set

    private val startOffset: Int
        get() = when (direction) {
            ScrollDirection.LEFT -> -displaySize
            ScrollDirection.RIGHT -> contentWidth
        }

    fun advance() {
        offset += direction.step
        val passedEnd = when (direction) {
            ScrollDirection.LEFT -> offset > contentWidth
            ScrollDirection.RIGHT -> offset < -displaySize
        }
        if (passedEnd) {
            offset = startOffset
            hasFinishedCycle = true
        }
    }

    fun reset() {
        offset = startOffset
        hasFinishedCycle = false
    }
}

enum class ScrollDirection(val step: Int) {
    LEFT(1),
    RIGHT(-1),
}
