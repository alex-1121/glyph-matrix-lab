package com.sajenko.glyphtoys.repository

import android.content.SharedPreferences
import androidx.core.content.edit
import com.sajenko.glyphtoys.models.ActiveGlyphSelection
import com.sajenko.glyphtoys.models.CustomGlyphImage
import com.sajenko.glyphtoys.models.DisplayPriority
import com.sajenko.glyphtoys.toys.ScrollDirection
import com.sajenko.glyphtoys.toys.ScrollSpeed
import com.sajenko.glyphtoys.serialization.GlyphImageSerializer

class GlyphImageRepository(private val prefs: SharedPreferences) {
    fun getAllImages(): List<CustomGlyphImage> {
        return imageIds().mapNotNull(::getImage)
    }

    fun getImage(id: String): CustomGlyphImage? {
        val name = prefs.getString(imageNameKey(id), null) ?: return null
        val pixels = prefs.getString(imagePixelsKey(id), null) ?: return null
        val createdAt = prefs.getLong(imageCreatedKey(id), MissingTimestamp)
        val updatedAt = prefs.getLong(imageUpdatedKey(id), MissingTimestamp)
        if (
            createdAt == MissingTimestamp ||
            updatedAt == MissingTimestamp ||
            GlyphImageSerializer.binaryToPixelGrid(pixels) == null
        ) {
            return null
        }
        return CustomGlyphImage(
            id = id,
            name = name,
            pixels = pixels,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    fun saveImage(image: CustomGlyphImage) {
        require(GlyphImageSerializer.binaryToPixelGrid(image.pixels) != null) {
            "Custom glyph image pixel data must be a 169 character binary string"
        }

        val nextIds = imageIds().toMutableList()
        if (!nextIds.contains(image.id)) {
            nextIds.add(image.id)
        }

        prefs.edit(commit = true) {
            putString(KeyImageList, nextIds.joinToString(","))
            putString(imageNameKey(image.id), image.name)
            putString(imagePixelsKey(image.id), image.pixels)
            putLong(imageCreatedKey(image.id), image.createdAt)
            putLong(imageUpdatedKey(image.id), image.updatedAt)
        }
    }

    fun deleteImage(id: String) {
        val nextIds = imageIds().filterNot { it == id }
        prefs.edit(commit = true) {
            putString(KeyImageList, nextIds.joinToString(","))
            remove(imageNameKey(id))
            remove(imagePixelsKey(id))
            remove(imageCreatedKey(id))
            remove(imageUpdatedKey(id))

            if (prefs.getString(KeyActiveSelectionId, null) == id) {
                remove(KeyActiveSelectionId)
                remove(KeyActiveSelectionMode)
                remove(KeyActiveSelectionUpdated)
            }
        }
    }

    fun seedImagesOnce(seedVersionKey: String, version: Int, images: List<CustomGlyphImage>) {
        if (prefs.getInt(seedVersionKey, 0) >= version) {
            return
        }

        images.forEach { image ->
            if (getImage(image.id) == null) {
                saveImage(image)
            }
        }

        prefs.edit(commit = true) {
            putInt(seedVersionKey, version)
        }
    }

    fun setActiveSelection(selection: ActiveGlyphSelection) {
        if (selection.mode.requiresImage() && selection.imageId?.let(::getImage) == null) {
            clearActiveSelection()
            return
        }

        prefs.edit(commit = true) {
            putString(KeyActiveSelectionMode, selection.mode.name)
            putLong(KeyActiveSelectionUpdated, selection.updatedAt)

            if (selection.imageId == null) {
                remove(KeyActiveSelectionId)
            } else {
                putString(KeyActiveSelectionId, selection.imageId)
            }
        }
    }

    fun getActiveSelection(): ActiveGlyphSelection? {
        val modeName = prefs.getString(KeyActiveSelectionMode, null) ?: return null
        val updatedAt = prefs.getLong(KeyActiveSelectionUpdated, MissingTimestamp)
        val mode = runCatching { DisplayPriority.valueOf(modeName) }.getOrNull() ?: return null
        if (updatedAt == MissingTimestamp) {
            return null
        }

        val imageId = prefs.getString(KeyActiveSelectionId, null)
        if (mode.requiresImage() && (imageId == null || getImage(imageId) == null)) {
            return null
        }

        return ActiveGlyphSelection(
            imageId = imageId,
            mode = mode,
            updatedAt = updatedAt,
        )
    }

    fun clearActiveSelection() {
        prefs.edit(commit = true) {
            remove(KeyActiveSelectionId)
            remove(KeyActiveSelectionMode)
            remove(KeyActiveSelectionUpdated)
        }
    }

    // ------------------------------------------------------------------
    // Scrolling text
    // ------------------------------------------------------------------

    fun getScrollingText(): String? {
        return prefs.getString(KeyScrollingText, null)
    }

    fun getScrollingTextMessages(): List<String> {
        val savedMessages = prefs.getString(KeyScrollingTextMessages, null)
            ?.split('\n')
            ?.map(String::trim)
            ?.filter(String::isNotEmpty)
            .orEmpty()
        if (savedMessages.isNotEmpty()) return savedMessages
        return getScrollingText()?.trim()?.takeIf(String::isNotEmpty)?.let(::listOf).orEmpty()
    }

    fun isScrollingTextEnabled(): Boolean {
        return prefs.getBoolean(KeyScrollingTextEnabled, false)
    }

    /** Scroll speed in pixels per second, clamped to [ScrollSpeed]'s range. */
    fun getScrollingTextSpeed(): Int {
        return ScrollSpeed.clamp(prefs.getInt(KeyScrollingTextSpeed, ScrollSpeed.DEFAULT_PX_PER_SEC))
    }

    fun getScrollingTextStyle(): String {
        return when (prefs.getString(KeyScrollingTextStyle, ScrollingStyleLarge)) {
            ScrollingStyleCompact -> ScrollingStyleCompact
            ScrollingStyleMedium -> ScrollingStyleMedium
            else -> ScrollingStyleLarge
        }
    }

    fun getScrollingTextPauseMs(): Long {
        return prefs.getLong(KeyScrollingTextPauseMs, DEFAULT_CYCLE_PAUSE_MS)
            .coerceIn(MIN_CYCLE_PAUSE_MS, MAX_CYCLE_PAUSE_MS)
    }

    fun getScrollingTextRepeatCount(): Int {
        return prefs.getInt(KeyScrollingTextRepeatCount, DEFAULT_REPEAT_COUNT)
            .coerceIn(MIN_REPEAT_COUNT, MAX_REPEAT_COUNT)
    }

    fun getScrollingTextDirection(): ScrollDirection {
        return when (prefs.getString(KeyScrollingTextDirection, ScrollDirection.LEFT.name)) {
            ScrollDirection.RIGHT.name -> ScrollDirection.RIGHT
            else -> ScrollDirection.LEFT
        }
    }

    fun isScrollingTextHoldCentered(): Boolean {
        return prefs.getBoolean(KeyScrollingTextHoldCentered, false)
    }

    fun setScrollingText(
        text: String,
        enabled: Boolean,
        speed: Int = ScrollSpeed.DEFAULT_PX_PER_SEC,
        style: String = ScrollingStyleLarge,
        messages: List<String> = listOf(text),
        pauseMs: Long = DEFAULT_CYCLE_PAUSE_MS,
        repeatCount: Int = DEFAULT_REPEAT_COUNT,
        direction: ScrollDirection = ScrollDirection.LEFT,
        holdCentered: Boolean = false,
    ) {
        val normalizedMessages = messages.map(String::trim).filter(String::isNotEmpty)
        val normalizedText = normalizedMessages.firstOrNull() ?: text.trim()
        prefs.edit(commit = true) {
            putString(KeyScrollingText, normalizedText)
            putString(KeyScrollingTextMessages, normalizedMessages.joinToString("\n"))
            putBoolean(KeyScrollingTextEnabled, enabled)
            putInt(KeyScrollingTextSpeed, speed)
            putString(KeyScrollingTextStyle, style)
            putLong(KeyScrollingTextPauseMs, pauseMs.coerceIn(MIN_CYCLE_PAUSE_MS, MAX_CYCLE_PAUSE_MS))
            putInt(KeyScrollingTextRepeatCount, repeatCount.coerceIn(MIN_REPEAT_COUNT, MAX_REPEAT_COUNT))
            putString(KeyScrollingTextDirection, direction.name)
            putBoolean(KeyScrollingTextHoldCentered, holdCentered)
        }
    }

    fun clearScrollingText() {
        prefs.edit(commit = true) {
            remove(KeyScrollingText)
            remove(KeyScrollingTextMessages)
            putBoolean(KeyScrollingTextEnabled, false)
        }
    }

    fun registerChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    private fun imageIds(): List<String> {
        val rawIds = prefs.getString(KeyImageList, null).orEmpty()
        if (rawIds.isBlank()) {
            return emptyList()
        }
        return rawIds.split(",").filter { it.isNotBlank() }
    }

    companion object {
        const val PreferencesName = "glyph_images"
        const val KeyImageList = "image_list"
        const val KeyActiveSelectionId = "active_selection_id"
        const val KeyActiveSelectionMode = "active_selection_mode"
        const val KeyActiveSelectionUpdated = "active_selection_updated"
        const val KeyScrollingText = "scrolling_text_content"
        const val KeyScrollingTextEnabled = "scrolling_text_enabled"
        // px/s; a new key so values from the old 1-10 scale are ignored
        const val KeyScrollingTextSpeed = "scrolling_text_speed_px_s"
        const val KeyScrollingTextStyle = "scrolling_text_style"
        const val KeyScrollingTextMessages = "scrolling_text_messages"
        const val KeyScrollingTextPauseMs = "scrolling_text_pause_ms"
        const val KeyScrollingTextRepeatCount = "scrolling_text_repeat_count"
        const val KeyScrollingTextDirection = "scrolling_text_direction"
        const val KeyScrollingTextHoldCentered = "scrolling_text_hold_centered"
        const val ScrollingStyleLarge = "LARGE"
        const val ScrollingStyleMedium = "MEDIUM"
        const val ScrollingStyleCompact = "COMPACT"
        const val MIN_CYCLE_PAUSE_MS = 1_000L
        const val MAX_CYCLE_PAUSE_MS = 30_000L
        const val DEFAULT_CYCLE_PAUSE_MS = 2_000L
        const val DEFAULT_REPEAT_COUNT = 0
        const val MIN_REPEAT_COUNT = 0
        const val MAX_REPEAT_COUNT = 20
        private const val MissingTimestamp = -1L

        fun imageNameKey(id: String): String = "image_${id}_name"
        fun imagePixelsKey(id: String): String = "image_${id}_pixels"
        fun imageCreatedKey(id: String): String = "image_${id}_created"
        fun imageUpdatedKey(id: String): String = "image_${id}_updated"
    }
}

private fun DisplayPriority.requiresImage(): Boolean {
    return when (this) {
        DisplayPriority.COMPOSITE -> false
        DisplayPriority.IDLE_ONLY,
        DisplayPriority.ALWAYS_ON -> true
    }
}
