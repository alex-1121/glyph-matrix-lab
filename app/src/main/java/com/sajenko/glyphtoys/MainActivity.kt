package com.sajenko.glyphtoys

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.sajenko.glyphtoys.models.ActiveGlyphSelection
import com.sajenko.glyphtoys.models.CustomGlyphImage
import com.sajenko.glyphtoys.models.DisplayPriority
import com.sajenko.glyphtoys.repository.GlyphImageRepository
import com.sajenko.glyphtoys.serialization.GlyphImageSerializer
import com.sajenko.glyphtoys.toys.AodToySelectionAdvisor
import com.sajenko.glyphtoys.toys.FrameBuilders
import com.sajenko.glyphtoys.toys.GlyphFont
import com.sajenko.glyphtoys.toys.LiveGlyphFrame
import com.sajenko.glyphtoys.toys.LiveGlyphMode
import com.sajenko.glyphtoys.toys.LiveGlyphPreview
import com.sajenko.glyphtoys.toys.LiveGlyphSource
import com.sajenko.glyphtoys.toys.NTypeTextScroller
import com.sajenko.glyphtoys.toys.PixelGrid
import com.sajenko.glyphtoys.toys.RepositoryScrollingTextProvider
import com.sajenko.glyphtoys.toys.ScrollDirection
import com.sajenko.glyphtoys.toys.ScrollSpeed
import com.sajenko.glyphtoys.toys.TextFrameScroller
import com.sajenko.glyphtoys.toys.TextScroller
import com.sajenko.glyphtoys.views.GlyphMatrixView
import java.util.Calendar

class MainActivity : Activity(), LiveGlyphPreview.Listener {
    private lateinit var repository: GlyphImageRepository
    private lateinit var permissionStatus: TextView
    private lateinit var permissionSettingsButton: Button
    private lateinit var configuredLabel: TextView
    private lateinit var configuredMatrixView: GlyphMatrixView
    private lateinit var aodWarningContainer: LinearLayout
    private lateinit var aodWarningMessage: TextView
    private lateinit var aodWarningButton: Button
    private lateinit var glyphListContainer: LinearLayout
    private var liveFrame: LiveGlyphFrame? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        repository = GlyphImageRepository(
            getSharedPreferences(GlyphImageRepository.PreferencesName, Context.MODE_PRIVATE),
        )
        ShowcaseGlyphImages.seedIfNeeded(this, repository)
        bindViews()
        permissionSettingsButton.setOnClickListener { openAppSettings() }
        aodWarningButton.setOnClickListener { openAodToyPicker() }
        ensureAudioPermission()
    }

    override fun onStart() {
        super.onStart()
        LiveGlyphPreview.addListener(this)
    }

    override fun onResume() {
        super.onResume()
        refreshHome()
    }

    override fun onStop() {
        LiveGlyphPreview.removeListener(this)
        super.onStop()
    }

    override fun onLiveGlyphFrame(frame: LiveGlyphFrame?) {
        liveFrame = frame
        updateConfiguredPreview()
    }

    private fun bindViews() {
        findViewById<View>(R.id.mainRoot).applySystemBarsPadding()
        permissionStatus = findViewById(R.id.permissionStatus)
        permissionSettingsButton = findViewById(R.id.permissionSettingsButton)
        configuredLabel = findViewById(R.id.configuredLabel)
        configuredMatrixView = findViewById(R.id.configuredMatrixView)
        aodWarningContainer = findViewById(R.id.aodWarningContainer)
        aodWarningMessage = findViewById(R.id.aodWarningMessage)
        aodWarningButton = findViewById(R.id.aodWarningButton)
        glyphListContainer = findViewById(R.id.glyphListContainer)
    }

    private fun ensureAudioPermission() {
        if (hasAudioPermission()) {
            return
        }

        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.RECORD_AUDIO),
            REQUEST_AUDIO,
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_AUDIO) {
            refreshHome()
        }
    }

    private fun refreshHome() {
        updatePermissionStatus()
        updateConfiguredPreview()
        rebuildGlyphList()
    }

    private fun updatePermissionStatus() {
        val hasPermission = hasAudioPermission()
        permissionStatus.visibility = if (hasPermission) View.GONE else View.VISIBLE
        if (!hasPermission) {
            permissionStatus.text = getString(R.string.permission_status_denied)
        }
        permissionSettingsButton.visibility = if (hasPermission) View.GONE else View.VISIBLE
    }

    private fun updateConfiguredPreview() {
        val frame = liveFrame ?: LiveGlyphPreview.latestFrame()
        val selection = repository.getActiveSelection()
        if (frame != null) {
            configuredMatrixView.maskedGrid = null
            configuredMatrixView.pixelGrid = frame.grid
            configuredMatrixView.interactiveMode = false
            configuredLabel.text = "${getString(R.string.live_display_label)} ${liveModeLabel(frame.mode)}"
            updateAodWarning(selection, frame)
            return
        }

        configuredMatrixView.maskedGrid = null
        configuredMatrixView.interactiveMode = false

        when (selection?.mode) {
            DisplayPriority.COMPOSITE -> {
                configuredMatrixView.pixelGrid = currentClockGrid()
                configuredLabel.text =
                    "${getString(R.string.configured_display_label)} ${getString(R.string.configured_composite_clock)}"
            }
            DisplayPriority.IDLE_ONLY,
            DisplayPriority.ALWAYS_ON -> {
                val image = selection.imageId?.let(repository::getImage)
                val grid = image?.pixels?.let(GlyphImageSerializer::binaryToPixelGrid)

                configuredMatrixView.pixelGrid = grid ?: PixelGrid()
                configuredLabel.text = if (image != null) {
                    "${getString(R.string.configured_display_label)} ${image.name} - ${modeLabel(selection.mode)}"
                } else {
                    "${getString(R.string.configured_display_label)} ${getString(R.string.no_selection)}"
                }
            }
            null -> {
                configuredMatrixView.pixelGrid = PixelGrid()
                configuredLabel.text =
                    "${getString(R.string.configured_display_label)} ${getString(R.string.no_selection)}"
            }
        }
        updateAodWarning(selection, null)
    }

    private fun updateAodWarning(selection: ActiveGlyphSelection?, frame: LiveGlyphFrame?) {
        val guidance = AodToySelectionAdvisor.guidanceFor(
            mode = selection?.mode,
            actualSource = frame?.source,
            scrollingTextEnabled = repository.isScrollingTextEnabled(),
        )

        if (guidance == null) {
            aodWarningContainer.visibility = View.GONE
            return
        }

        aodWarningMessage.text = getString(
            R.string.aod_warning_message,
            toySourceLabel(guidance.expectedSource),
        )
        aodWarningContainer.visibility = View.VISIBLE
    }

    private fun rebuildGlyphList() {
        glyphListContainer.removeAllViews()
        val selection = repository.getActiveSelection()
        val (showcaseImages, userImages) = repository.getAllImages()
            .partition(ShowcaseGlyphImages::isShowcaseImage)

        addCompositeItem()
        addScrollingTextItem()
        addCreateNewItem()
        userImages
            .sortedByDescending { image -> image.createdAt }
            .forEach { image -> addGlyphImageItem(image, selection) }
        showcaseImages.forEach { image -> addGlyphImageItem(image, selection) }
    }

    private fun addGlyphImageItem(image: CustomGlyphImage, selection: ActiveGlyphSelection?) {
        val item = layoutInflater.inflate(R.layout.item_glyph_image, glyphListContainer, false)
        val thumbnail = item.findViewById<GlyphMatrixView>(R.id.imageThumbnail)
        val name = item.findViewById<TextView>(R.id.imageName)
        val mode = item.findViewById<TextView>(R.id.imageMode)
        val badge = item.findViewById<TextView>(R.id.activeBadge)

        thumbnail.pixelGrid = GlyphImageSerializer.binaryToPixelGrid(image.pixels) ?: PixelGrid()
        thumbnail.maskedGrid = null
        thumbnail.interactiveMode = false
        name.text = image.name
        mode.text = if (selection?.imageId == image.id) {
            modeLabel(selection.mode)
        } else {
            getString(R.string.no_selection)
        }
        badge.visibility = if (selection?.imageId == image.id) View.VISIBLE else View.GONE
        item.setOnClickListener {
            startActivity(ImageEditorActivity.viewIntent(this, image.id))
        }
        glyphListContainer.addView(item)
    }

    private fun addCompositeItem() {
        val item = layoutInflater.inflate(R.layout.item_glyph_composite, glyphListContainer, false)
        item.setOnClickListener {
            startActivity(CompositeInfoActivity.intent(this))
        }
        glyphListContainer.addView(item)
    }

    private fun addScrollingTextItem() {
        val item = layoutInflater.inflate(R.layout.item_glyph_scrolling_text, glyphListContainer, false)
        val badge = item.findViewById<TextView>(R.id.scrollingTextActiveBadge)
        val currentContainer = item.findViewById<View>(R.id.scrollingTextCurrentContainer)
        val currentValue = item.findViewById<TextView>(R.id.scrollingTextCurrentValue)
        val desc = item.findViewById<TextView>(R.id.scrollingTextDesc)

        val isEnabled = repository.isScrollingTextEnabled()
        val currentText = repository.getScrollingText()
        val speed = repository.getScrollingTextSpeed()
        val style = repository.getScrollingTextStyle()

        badge.visibility = if (isEnabled) View.VISIBLE else View.GONE
        if (isEnabled && !currentText.isNullOrBlank()) {
            currentContainer.visibility = View.VISIBLE
            currentValue.text = currentText
            val styleLabel = when (style) {
                GlyphImageRepository.ScrollingStyleCompact -> getString(R.string.scrolling_text_style_compact)
                GlyphImageRepository.ScrollingStyleMedium -> getString(R.string.scrolling_text_style_medium)
                else -> getString(R.string.scrolling_text_style_large)
            }
            desc.text = getString(R.string.scrolling_text_style_speed, styleLabel, speed)
        } else {
            currentContainer.visibility = View.GONE
            desc.text = getString(R.string.scrolling_text_card_desc)
        }

        item.setOnClickListener {
            showScrollingTextDialog()
        }
        glyphListContainer.addView(item)
    }

    private fun showScrollingTextDialog() {
        val currentMessages = repository.getScrollingTextMessages()
        val isEnabled = repository.isScrollingTextEnabled()
        val currentSpeed = repository.getScrollingTextSpeed()
        val currentStyle = repository.getScrollingTextStyle()
        val currentDirection = repository.getScrollingTextDirection()
        val currentPauseSeconds = (repository.getScrollingTextPauseMs() / 1_000L).toInt()
        val currentRepeatCount = repository.getScrollingTextRepeatCount()
        val currentHoldCentered = repository.isScrollingTextHoldCentered()

        val view = layoutInflater.inflate(R.layout.dialog_scrolling_text, null)
        val editScrollingText = view.findViewById<EditText>(R.id.editScrollingText)
        val unsupportedCharacters = view.findViewById<TextView>(R.id.unsupportedCharacters)
        val preview = view.findViewById<GlyphMatrixView>(R.id.scrollingTextPreview)
        val labelSpeed = view.findViewById<TextView>(R.id.labelSpeed)
        val speedSeekBar = view.findViewById<SeekBar>(R.id.speedSeekBar)
        val pauseSeekBar = view.findViewById<SeekBar>(R.id.pauseSeekBar)
        val repeatSeekBar = view.findViewById<SeekBar>(R.id.repeatSeekBar)
        val labelPause = view.findViewById<TextView>(R.id.labelPause)
        val labelRepeat = view.findViewById<TextView>(R.id.labelRepeat)
        val radioLarge = view.findViewById<RadioButton>(R.id.radioLarge)
        val radioMedium = view.findViewById<RadioButton>(R.id.radioMedium)
        val radioCompact = view.findViewById<RadioButton>(R.id.radioCompact)
        val radioLeft = view.findViewById<RadioButton>(R.id.radioLeft)
        val radioRight = view.findViewById<RadioButton>(R.id.radioRight)
        val radioScroll = view.findViewById<RadioButton>(R.id.radioScroll)
        val radioHold = view.findViewById<RadioButton>(R.id.radioHold)
        val previewHandler = Handler(Looper.getMainLooper())

        editScrollingText.setText(currentMessages.joinToString("\n"))
        speedSeekBar.progress = currentSpeed
        labelSpeed.text = getString(R.string.scrolling_text_speed, currentSpeed)
        pauseSeekBar.progress = currentPauseSeconds
        repeatSeekBar.progress = currentRepeatCount
        labelPause.text = resources.getQuantityString(
            R.plurals.scrolling_text_pause,
            currentPauseSeconds,
            currentPauseSeconds,
        )
        labelRepeat.text = getString(
            R.string.scrolling_text_repeat,
            if (currentRepeatCount == 0) getString(R.string.scrolling_text_repeat_forever) else currentRepeatCount.toString(),
        )

        when (currentStyle) {
            GlyphImageRepository.ScrollingStyleCompact -> radioCompact.isChecked = true
            GlyphImageRepository.ScrollingStyleMedium -> radioMedium.isChecked = true
            else -> radioLarge.isChecked = true
        }
        if (currentDirection == ScrollDirection.RIGHT) radioRight.isChecked = true else radioLeft.isChecked = true
        if (currentHoldCentered) radioHold.isChecked = true else radioScroll.isChecked = true

        val builder = AlertDialog.Builder(this)
            .setTitle(getString(R.string.scrolling_text_dialog_title))
            .setView(view)
            .setPositiveButton(getString(R.string.scrolling_text_btn_enable), null)

        if (isEnabled) {
            builder.setNeutralButton(getString(R.string.scrolling_text_btn_disable)) { _, _ ->
                repository.setScrollingText(
                    text = repository.getScrollingText().orEmpty(),
                    enabled = false,
                    speed = repository.getScrollingTextSpeed(),
                    style = repository.getScrollingTextStyle(),
                    messages = repository.getScrollingTextMessages(),
                    pauseMs = repository.getScrollingTextPauseMs(),
                    repeatCount = repository.getScrollingTextRepeatCount(),
                    direction = repository.getScrollingTextDirection(),
                    holdCentered = repository.isScrollingTextHoldCentered(),
                )
                Toast.makeText(this, getString(R.string.toast_scrolling_text_disabled), Toast.LENGTH_SHORT).show()
                rebuildGlyphList()
                updateConfiguredPreview()
            }
        }

        builder.setNegativeButton(getString(R.string.btn_cancel), null)
        val dialog = builder.create()
        var previewScroller: TextFrameScroller? = null
        var previewRunnable: Runnable? = null
        var positiveButton: Button? = null

        fun messagesFromInput(): List<String> =
            editScrollingText.text.toString().lines().map(String::trim).filter(String::isNotEmpty)

        fun selectedStyle(): String = when {
            radioCompact.isChecked -> GlyphImageRepository.ScrollingStyleCompact
            radioMedium.isChecked -> GlyphImageRepository.ScrollingStyleMedium
            else -> GlyphImageRepository.ScrollingStyleLarge
        }

        fun selectedDirection(): ScrollDirection =
            if (radioRight.isChecked) ScrollDirection.RIGHT else ScrollDirection.LEFT

        fun updatePreview() {
            previewRunnable?.let(previewHandler::removeCallbacks)
            previewRunnable = null
            val message = messagesFromInput().firstOrNull()
            if (message.isNullOrEmpty()) {
                previewScroller = null
                preview.pixelGrid = PixelGrid()
                return
            }

            val scroller = createScrollingTextScroller(message, selectedStyle(), selectedDirection())
            previewScroller = scroller
            if (radioHold.isChecked) {
                val centered = scroller.centeredFrame()
                if (centered != null) {
                    preview.pixelGrid = centered
                    return
                }
            }

            val tick = object : Runnable {
                override fun run() {
                    val activeScroller = previewScroller ?: return
                    preview.pixelGrid = activeScroller.nextFrame()
                    if (activeScroller.hasFinishedCycle) activeScroller.reset()
                    previewHandler.postDelayed(this, ScrollSpeed.tickDelayMs(speedSeekBar.progress))
                }
            }
            previewRunnable = tick
            tick.run()
        }

        fun updateValidation() {
            val messages = messagesFromInput()
            val unsupported: List<Char> = messages.flatMap { message ->
                message.filter { character -> !GlyphFont.isSupported(character) }.toList()
            }.distinct()
            val holdInvalid = radioHold.isChecked && messages.any { message: String ->
                createScrollingTextScroller(message, selectedStyle(), selectedDirection()).centeredFrame() == null
            }
            val warnings = mutableListOf<String>()
            if (unsupported.isNotEmpty()) {
                warnings.add(getString(R.string.scrolling_text_unsupported, unsupported.joinToString(" ")))
            }
            if (holdInvalid) warnings.add(getString(R.string.scrolling_text_hold_too_long))
            unsupportedCharacters.text = warnings.joinToString("\n")
            unsupportedCharacters.visibility = if (warnings.isEmpty()) View.GONE else View.VISIBLE
            positiveButton?.isEnabled = messages.isNotEmpty() && warnings.isEmpty()
            updatePreview()
        }

        dialog.setOnShowListener {
            positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            positiveButton?.setOnClickListener {
                val messages = messagesFromInput()
                if (messages.isEmpty() || messages.any { message ->
                        message.any { !GlyphFont.isSupported(it) } ||
                            (radioHold.isChecked &&
                                createScrollingTextScroller(message, selectedStyle(), selectedDirection()).centeredFrame() == null)
                    }
                ) return@setOnClickListener

                repository.setScrollingText(
                    text = messages.first(),
                    enabled = true,
                    speed = speedSeekBar.progress,
                    style = selectedStyle(),
                    messages = messages,
                    pauseMs = pauseSeekBar.progress * 1_000L,
                    repeatCount = repeatSeekBar.progress,
                    direction = selectedDirection(),
                    holdCentered = radioHold.isChecked,
                )
                Toast.makeText(this, getString(R.string.toast_scrolling_text_enabled), Toast.LENGTH_SHORT).show()
                rebuildGlyphList()
                updateConfiguredPreview()
                dialog.dismiss()
            }

            val watcher = object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = updateValidation()
                override fun afterTextChanged(s: Editable?) = Unit
            }
            editScrollingText.addTextChangedListener(watcher)
            val refreshListener = { _: View -> updateValidation() }
            listOf(radioLarge, radioMedium, radioCompact, radioLeft, radioRight, radioScroll, radioHold)
                .forEach { it.setOnClickListener(refreshListener) }

            speedSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    labelSpeed.text = getString(R.string.scrolling_text_speed, progress)
                    updatePreview()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
            pauseSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    labelPause.text = resources.getQuantityString(
                        R.plurals.scrolling_text_pause,
                        progress,
                        progress,
                    )
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
            repeatSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    labelRepeat.text = getString(
                        R.string.scrolling_text_repeat,
                        if (progress == 0) getString(R.string.scrolling_text_repeat_forever) else progress.toString(),
                    )
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
            updateValidation()
        }
        dialog.setOnDismissListener {
            previewRunnable?.let(previewHandler::removeCallbacks)
            previewScroller = null
        }
        dialog.show()
    }

    private fun createScrollingTextScroller(
        text: String,
        style: String,
        direction: ScrollDirection,
    ): TextFrameScroller = when (style) {
        GlyphImageRepository.ScrollingStyleLarge ->
            NTypeTextScroller.createOrNull(text, direction = direction) ?: TextScroller(text, direction)
        GlyphImageRepository.ScrollingStyleMedium ->
            NTypeTextScroller.createOrNull(
                text,
                fontSize = RepositoryScrollingTextProvider.MEDIUM_FONT_SIZE,
                direction = direction,
                maxTextHeight = RepositoryScrollingTextProvider.MEDIUM_FONT_MAX_HEIGHT_PX,
            ) ?: TextScroller(text, direction)
        else -> TextScroller(text, direction)
    }

    private fun addCreateNewItem() {
        val item = layoutInflater.inflate(R.layout.item_glyph_create_new, glyphListContainer, false)
        item.setOnClickListener {
            startActivity(ImageEditorActivity.createIntent(this))
        }
        glyphListContainer.addView(item)
    }

    private fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        startActivity(intent)
    }

    private fun openAodToyPicker() {
        val intent = Intent().setComponent(
            ComponentName(
                "com.nothing.thirdparty",
                "com.nothing.thirdparty.matrix.toys.manager.AodToySelectActivity",
            ),
        )
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // The AOD toy picker is only available on supported Nothing devices.
        }
    }

    private fun modeLabel(mode: DisplayPriority): String {
        return when (mode) {
            DisplayPriority.COMPOSITE -> getString(R.string.priority_composite_clock)
            DisplayPriority.IDLE_ONLY -> getString(R.string.priority_idle_only)
            DisplayPriority.ALWAYS_ON -> getString(R.string.priority_always_on)
        }
    }

    private fun liveModeLabel(mode: LiveGlyphMode): String {
        return when (mode) {
            LiveGlyphMode.CALL -> getString(R.string.live_mode_call)
            LiveGlyphMode.CLOCK -> getString(R.string.live_mode_clock)
            LiveGlyphMode.CUSTOM_IDLE -> getString(R.string.live_mode_custom_idle)
            LiveGlyphMode.EQUALIZER -> getString(R.string.live_mode_equalizer)
            LiveGlyphMode.SCROLLING_TEXT -> getString(R.string.live_mode_scrolling_text)
            LiveGlyphMode.STATIC_IMAGE -> getString(R.string.live_mode_static_image)
        }
    }

    private fun toySourceLabel(source: LiveGlyphSource): String {
        return when (source) {
            LiveGlyphSource.COMPOSITE_TOY -> getString(R.string.toy_name_composite)
            LiveGlyphSource.STATIC_IMAGE_TOY -> getString(R.string.toy_name_static)
        }
    }

    private fun currentClockGrid(): PixelGrid {
        val calendar = Calendar.getInstance()
        return FrameBuilders.buildClockGrid(
            hour = calendar.get(Calendar.HOUR_OF_DAY),
            minute = calendar.get(Calendar.MINUTE),
        )
    }

    private companion object {
        const val REQUEST_AUDIO = 1001
    }
}
