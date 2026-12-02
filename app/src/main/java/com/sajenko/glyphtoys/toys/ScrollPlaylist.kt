package com.sajenko.glyphtoys.toys

/**
 * Tracks which message is active and inserts a pause between complete scroll passes.
 *
 * A repeat count of zero means the playlist repeats indefinitely; otherwise it is the
 * number of complete playlist rounds.
 */
class ScrollPlaylist(
    private val messageCount: Int,
    private val repeatCount: Int,
) {
    init {
        require(messageCount > 0) { "A scrolling playlist must contain a message" }
        require(repeatCount >= 0) { "Repeat count cannot be negative" }
    }

    var messageIndex: Int = 0
        private set
    var completedRounds: Int = 0
        private set
    var isPaused: Boolean = false
        private set
    var isFinished: Boolean = false
        private set

    val isActive: Boolean
        get() = !isPaused && !isFinished

    fun finishCurrentMessage() {
        if (!isActive) return

        if (messageIndex < messageCount - 1) {
            messageIndex++
        } else {
            completedRounds++
            if (repeatCount > 0 && completedRounds >= repeatCount) {
                isFinished = true
                return
            }
            messageIndex = 0
        }
        isPaused = true
    }

    fun resumeAfterPause() {
        if (!isFinished) isPaused = false
    }
}
