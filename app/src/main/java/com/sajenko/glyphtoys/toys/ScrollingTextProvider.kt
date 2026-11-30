package com.sajenko.glyphtoys.toys

import com.sajenko.glyphtoys.repository.GlyphImageRepository

/**
 * Provides scrolling text state to [CompositeToyController].
 *
 * Returns whether scrolling text mode is active, and produces successive
 * scroll frames on demand via [nextScrollFrame].
 */
interface ScrollingTextProvider {
    fun isScrollingTextActive(): Boolean
    fun isCyclePauseActive(): Boolean
    fun hasPendingCycle(): Boolean
    fun currentFrame(): PixelGrid
    fun nextScrollFrame(): PixelGrid
    fun getScrollDelayMs(): Long
    fun getCyclePauseDelayMs(): Long
    fun resumeAfterCyclePause()
    fun reset()
}

/** Default no-op implementation used when no text is configured. */
object EmptyScrollingTextProvider : ScrollingTextProvider {
    override fun isScrollingTextActive(): Boolean = false
    override fun isCyclePauseActive(): Boolean = false
    override fun hasPendingCycle(): Boolean = false
    override fun currentFrame(): PixelGrid = PixelGrid()
    override fun nextScrollFrame(): PixelGrid = PixelGrid()
    override fun getScrollDelayMs(): Long = 80L
    override fun getCyclePauseDelayMs(): Long = 0L
    override fun resumeAfterCyclePause() = Unit
    override fun reset() = Unit
}

/**
 * Live implementation backed by a [TextFrameScroller]: [NTypeTextScroller] for the
 * Large style (falling back to [TextScroller] if NType can't render the text), and
 * [TextScroller] for Compact.
 * Call [refresh] whenever the user changes the text or toggles the feature.
 */
class RepositoryScrollingTextProvider(
    private val repository: GlyphImageRepository,
) : ScrollingTextProvider {

    @Volatile private var enabled: Boolean = false
    @Volatile private var scroller: TextFrameScroller? = null
    @Volatile private var scrollDelayMs: Long = 80L
    @Volatile private var cyclePauseDelayMs: Long = GlyphImageRepository.DEFAULT_CYCLE_PAUSE_MS
    @Volatile private var playlist: ScrollPlaylist? = null
    @Volatile private var messages: List<String> = emptyList()
    @Volatile private var scrollDirection = ScrollDirection.LEFT
    @Volatile private var holdCentered = false
    @Volatile private var scrollingStyle = GlyphImageRepository.ScrollingStyleLarge

    /** Reload text, style, timing and enabled state from the repository. */
    fun refresh() {
        messages = repository.getScrollingTextMessages()
        enabled = repository.isScrollingTextEnabled() && messages.isNotEmpty()
        scrollDirection = repository.getScrollingTextDirection()
        holdCentered = repository.isScrollingTextHoldCentered()
        scrollingStyle = repository.getScrollingTextStyle()
        playlist = if (enabled) {
            ScrollPlaylist(messages.size, repository.getScrollingTextRepeatCount())
        } else {
            null
        }
        scroller = if (enabled) createScroller(messages.first()) else null
        scrollDelayMs = ScrollSpeed.tickDelayMs(repository.getScrollingTextSpeed())
        cyclePauseDelayMs = repository.getScrollingTextPauseMs()
    }

    override fun isScrollingTextActive(): Boolean =
        enabled && playlist?.isActive == true && scroller != null

    override fun isCyclePauseActive(): Boolean = enabled && playlist?.isPaused == true

    override fun hasPendingCycle(): Boolean =
        enabled && playlist?.isFinished == false

    override fun currentFrame(): PixelGrid = scroller?.currentFrame() ?: PixelGrid()

    override fun nextScrollFrame(): PixelGrid {
        val currentScroller = scroller ?: return PixelGrid()
        val frame = currentScroller.nextFrame()
        if (currentScroller.hasFinishedCycle) {
            playlist?.finishCurrentMessage()
        }
        return frame
    }

    override fun getScrollDelayMs(): Long {
        val currentScroller = scroller
        return if (currentScroller is CenteredHoldScroller) {
            scrollDelayMs * currentScroller.frameCount
        } else {
            scrollDelayMs
        }
    }

    override fun getCyclePauseDelayMs(): Long = cyclePauseDelayMs

    override fun resumeAfterCyclePause() {
        val currentPlaylist = playlist ?: return
        if (!currentPlaylist.isPaused) return
        currentPlaylist.resumeAfterPause()
        scroller = createScroller(messages[currentPlaylist.messageIndex])
    }

    override fun reset() {
        playlist = if (enabled) {
            ScrollPlaylist(messages.size, repository.getScrollingTextRepeatCount())
        } else {
            null
        }
        scroller?.reset()
        if (enabled) scroller = createScroller(messages.first())
    }

    private fun createScroller(text: String): TextFrameScroller {
        val base = when (scrollingStyle) {
            GlyphImageRepository.ScrollingStyleLarge ->
                NTypeTextScroller.createOrNull(text, direction = scrollDirection) ?: TextScroller(text, scrollDirection)
            GlyphImageRepository.ScrollingStyleMedium ->
                NTypeTextScroller.createOrNull(
                    text,
                    fontSize = MEDIUM_FONT_SIZE,
                    direction = scrollDirection,
                    maxTextHeight = MEDIUM_FONT_MAX_HEIGHT_PX,
                )
                    ?: TextScroller(text, scrollDirection)
            else -> TextScroller(text, scrollDirection)
        }
        if (!holdCentered) return base
        val centeredFrame = base.centeredFrame() ?: return base
        return CenteredHoldScroller(base, centeredFrame)
    }

    private class CenteredHoldScroller(
        private val delegate: TextFrameScroller,
        private val frame: PixelGrid,
    ) : TextFrameScroller {
        val frameCount: Long = delegate.contentWidth.toLong() + TextScroller.DISPLAY_SIZE + 1
        override val contentWidth: Int get() = delegate.contentWidth
        override val hasFinishedCycle: Boolean get() = delegate.hasFinishedCycle
        override fun currentFrame(): PixelGrid = frame.copy()
        override fun nextFrame(): PixelGrid {
            repeat(frameCount.toInt()) { delegate.nextFrame() }
            return frame.copy()
        }
        override fun centeredFrame(): PixelGrid = frame.copy()
        override fun reset() = delegate.reset()
    }

    companion object {
        const val MEDIUM_FONT_SIZE = 12f
        const val MEDIUM_FONT_MAX_HEIGHT_PX = 9
    }
}
