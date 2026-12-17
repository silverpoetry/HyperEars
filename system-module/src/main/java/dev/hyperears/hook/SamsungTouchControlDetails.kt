package dev.hyperears.hook

import dev.hyperears.localization.localizedText

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import dev.hyperears.integration.EarbudState
import dev.hyperears.integration.SamsungBudsSettingsFeatureState
import dev.hyperears.integration.SamsungControlRequest
import dev.hyperears.integration.SamsungTouchAction
import dev.hyperears.integration.SamsungTouchGesture
import dev.hyperears.integration.SamsungTouchSide
import dev.hyperears.integration.SamsungNoiseCycle
import java.lang.ref.WeakReference

/** Protocol-backed second-level touch-control panel for Galaxy Buds2 Pro. */
internal class SamsungTouchControlDetails private constructor(
    anchor: View,
    private val address: String,
    private val environment: MiLinkCardEnvironment,
) : MiLinkToggleDetails {
    private val context = anchor.context
    private var closed = false
    private val popup = PopupWindow(context)
    private lateinit var pageTitle: TextView
    private lateinit var backButton: TextView
    private lateinit var pageScroll: ScrollView
    private lateinit var mainBody: LinearLayout
    private var page = 2
    private var cycleLeft = true
    private var controlsAvailable = false
    private val gestureRows = mutableListOf<GestureRow>()
    private lateinit var masterRow: ToggleRow
    private lateinit var leftActionRow: ActionRow
    private lateinit var rightActionRow: ActionRow
    private lateinit var volumeTouchRow: ToggleRow
    private var rendering = false
    private var lastState: SamsungBudsSettingsFeatureState? = null
    private val gestureSections = mutableListOf<View>()
    private var volumeSection: View? = null
    private var unsubscribeState: (() -> Unit)? = null

    init {
        popup.apply {
            contentView = buildContent()
            width = (context.resources.displayMetrics.widthPixels * 0.92f).toInt()
            height = (context.resources.displayMetrics.heightPixels * 0.82f).toInt()
            isFocusable = true
            isOutsideTouchable = true
            elevation = context.dp(18).toFloat()
            setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
            setOnDismissListener {
                closed = true
                unsubscribeState?.invoke()
                unsubscribeState = null

            }
        }
        unsubscribeState = environment.observeState(address) { state -> render(state) }
        anchor.post {
            if (closed) return@post
            runCatching {
                check(anchor.isAttachedToWindow && anchor.windowToken != null) {
                    "MiLink anchor has no window token"
                }
                popup.showAtLocation(anchor.rootView, Gravity.CENTER, 0, 0)
            }.onFailure {
                dismiss()
                ModuleLog.warn("MiLinkUi", "unable to open Samsung touch controls", it)
            }
        }
    }

    override fun render(state: EarbudState) {
        if (closed) return
        val feature = state.features.get<SamsungBudsSettingsFeatureState>()
        if (feature == null || !state.sessionActive || !state.connected) {
            dismiss()
            return
        }
        val previousFeature = lastState
        val previouslyAvailable = controlsAvailable
        if (feature != previousFeature) {
            ModuleLog.debug("MiLinkUi", "Samsung details state rev=${state.revision} " +
                "actionsPending=${feature.touchHoldActionsPending} cyclesPending=${feature.touchHoldCyclesPending} " +
                "left=${feature.touchHoldLeftAction} right=${feature.touchHoldRightAction}")
        }
        lastState = feature
        controlsAvailable = state.sessionActive && state.connected &&
            !feature.touchpadLocked && feature.touchHoldEnabled
        rendering = true
        try {
            masterRow.render(!feature.touchpadLocked, state.sessionActive && state.connected)
            val touchEnabled = !feature.touchpadLocked
            gestureRows.forEach {
                it.toggle.container.get()?.visibility = if (feature.touchGesturesSupported) View.VISIBLE else View.GONE
                it.render(feature, feature.touchGesturesSupported && touchEnabled && state.sessionActive && state.connected)
            }
            gestureSections.forEach { it.visibility = if (feature.touchGesturesSupported) View.VISIBLE else View.GONE }
            renderHoldFeedback()
            volumeTouchRow.render(feature.outsideDoubleTapEnabled, touchEnabled && state.sessionActive && state.connected)
            volumeTouchRow.container.get()?.visibility = if (feature.outsideDoubleTapSupported) View.VISIBLE else View.GONE
            volumeSection?.visibility = if (feature.outsideDoubleTapSupported) View.VISIBLE else View.GONE
            if (feature != previousFeature || controlsAvailable != previouslyAvailable) {
                if (page == 3) showHoldPage()
                if (page == 4) showCyclePage()
            }
        } finally {
            rendering = false
        }
    }

    override fun dismiss() {
        closed = true
        unsubscribeState?.invoke()
        unsubscribeState = null

        if (popup.isShowing) popup.dismiss()
    }

    private fun buildContent(): View {
        val primary = context.themeColor(android.R.attr.textColorPrimary, Color.rgb(32, 32, 32))
        val secondary = context.themeColor(android.R.attr.textColorSecondary, Color.rgb(110, 110, 110))
        val surface = context.themeColor(android.R.attr.colorBackground, Color.rgb(248, 248, 250))
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(22), context.dp(14), context.dp(22), context.dp(24))
            background = GradientDrawable().apply {
                setColor(surface)
                cornerRadius = context.dp(28).toFloat()
            }
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        backButton = text("‹", 30f, primary).apply {
            gravity = Gravity.CENTER
            contentDescription = localizedText("go_back")
            visibility = View.GONE
            setOnClickListener { navigateBack() }
        }
        header.addView(backButton, LinearLayout.LayoutParams(context.dp(40), context.dp(48)))
        pageTitle = text(localizedText("touch_controls"), 24f, primary)
        header.addView(pageTitle, LinearLayout.LayoutParams(0, context.dp(56), 1f))
        header.addView(text("×", 30f, primary).apply {
            gravity = Gravity.CENTER
            contentDescription = localizedText("off")
            setOnClickListener { dismiss() }
        }, LinearLayout.LayoutParams(context.dp(48), context.dp(48)))
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(surface)
                cornerRadius = context.dp(28).toFloat()
            }
            clipToOutline = true
            isFocusableInTouchMode = true
            setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_BACK && page > 2) {
                    if (event.action == KeyEvent.ACTION_UP) navigateBack()
                    true
                } else false
            }
        }
        header.setPadding(context.dp(22), context.dp(8), context.dp(16), context.dp(8))
        panel.addView(header)

        masterRow = addToggle(body, localizedText("touch_controls"), localizedText("master_switch")) { enabled ->
            sendMaster(enabled)
        }

        gestureSections += addSection(body, localizedText("media_controls"), secondary)
        gestureRows += addGesture(body, localizedText("play_or_pause"), localizedText("single_tap"), SamsungTouchGesture.SINGLE_TAP) { singleTapEnabled }
        gestureRows += addGesture(body, localizedText("play_next_track"), localizedText("double_tap"), SamsungTouchGesture.DOUBLE_TAP) { doubleTapEnabled }
        gestureRows += addGesture(body, localizedText("play_previous_track"), localizedText("triple_tap"), SamsungTouchGesture.TRIPLE_TAP) { tripleTapEnabled }

        addSection(body, localizedText("touch_and_hold"), secondary)
        gestureRows += addGesture(body, localizedText("enable_touch_and_hold"), localizedText("both_ears"), SamsungTouchGesture.TOUCH_AND_HOLD) { touchHoldEnabled }
        leftActionRow = addAction(body, localizedText("hold_left_earbud"))
        rightActionRow = addAction(body, localizedText("hold_right_earbud"))

        volumeSection = addSection(body, localizedText("touch_volume_controls"), secondary)
        volumeTouchRow = addToggle(body, localizedText("double_tap_the_earbud_edge_to_adjust_volume"), localizedText("left_decreases_right_increases")) { enabled ->
            if (!rendering) sendVolumeTouch(enabled)
        }

        gestureSections += addSection(body, localizedText("call_controls"), secondary)
        gestureRows += addGesture(body, localizedText("answer_or_end_a_call"), localizedText("double_tap"), SamsungTouchGesture.DOUBLE_TAP_CALL) {
            doubleTapCallEnabled
        }
        gestureRows += addGesture(body, localizedText("reject_a_call"), localizedText("touch_and_hold"), SamsungTouchGesture.TOUCH_AND_HOLD_CALL) {
            touchHoldCallEnabled
        }

        mainBody = body
        pageScroll = ScrollView(context).apply {
            isFillViewport = true
            addView(body, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        panel.addView(pageScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return panel
    }

    private fun addSection(parent: LinearLayout, title: String, color: Int): View {
        val heading = text(title, 14f, color).apply {
            setPadding(context.dp(4), context.dp(18), 0, context.dp(8))
        }
        parent.addView(heading)
        return heading
    }

    private fun addGesture(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        gesture: SamsungTouchGesture,
        value: SamsungBudsSettingsFeatureState.() -> Boolean,
    ): GestureRow {
        val row = addToggle(parent, title, subtitle) { enabled ->
            if (!rendering) sendGesture(gesture, enabled)
        }
        return GestureRow(row, gesture, value)
    }

    private fun addToggle(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        onChange: (Boolean) -> Unit,
    ): ToggleRow {
        val container = cardRow()
        val labels = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text(title, 17f, context.themeColor(android.R.attr.textColorPrimary, Color.BLACK)))
        labels.addView(text(subtitle, 13f, context.themeColor(android.R.attr.textColorSecondary, Color.GRAY)))
        val toggle = createToggle().apply {
            isSaveEnabled = false
            setOnCheckedChangeListener { _, checked -> if (!rendering) onChange(checked) }
        }
        container.addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        container.addView(toggle)
        parent.addView(container)
        return ToggleRow(WeakReference(container), WeakReference(toggle))
    }

    private fun addAction(
        parent: LinearLayout,
        title: String,
    ): ActionRow {
        val container = cardRow()
        val titleView = text(title, 16f, context.themeColor(android.R.attr.textColorPrimary, Color.BLACK))
        val valueView = text(localizedText("switch_noise_control_19ada5"), 14f, context.themeColor(android.R.attr.colorAccent, Color.rgb(48, 126, 246))).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        container.addView(titleView, LinearLayout.LayoutParams(0, context.dp(48), 1f))
        container.addView(valueView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(48)))
        val row = ActionRow(WeakReference(container), WeakReference(valueView))
        container.setOnClickListener { if (container.isEnabled) showHoldPage() }
        parent.addView(container)
        return row
    }

    private fun pageBody() = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(18), 0, context.dp(18), context.dp(20))
    }

    private fun displayPage(level: Int, title: String, body: View) {
        val scrollY = if (page == level) pageScroll.scrollY else 0
        page = level
        pageTitle.text = title
        backButton.visibility = if (level == 2) View.GONE else View.VISIBLE
        pageScroll.removeAllViews()
        pageScroll.addView(body)
        pageScroll.post { if (!closed && page == level) pageScroll.scrollTo(0, scrollY) }
    }

    private fun navigateBack() {
        when (page) {
            4 -> showHoldPage()
            3 -> {
                renderHoldFeedback()
                displayPage(2, localizedText("touch_controls"), mainBody)
            }
            else -> dismiss()
        }
    }

    private fun showHoldPage() {
        val feature = lastState ?: return
        val body = pageBody()
        val secondary = context.themeColor(android.R.attr.textColorSecondary, Color.GRAY)
        listOf(true, false).forEach { left ->
            addSection(body, if (left) localizedText("left") else localizedText("right"), secondary)
            val current = if (left) feature.displayedLeftAction else feature.displayedRightAction
            val cycle = if (left) feature.displayedLeftCycle else feature.displayedRightCycle
            // Keep the three official Buds2 Pro choices. Preserve Spotify readback
            // if it was configured elsewhere without advertising an unverified action.
            listOf(SamsungTouchAction.NOISE_CONTROL, SamsungTouchAction.VOICE_ASSISTANT,
                SamsungTouchAction.VOLUME).forEach { action ->
                val cyclesSupported = feature.touchHoldLeftCycle != null && feature.touchHoldRightCycle != null
                val subtitle = if (action == SamsungTouchAction.NOISE_CONTROL && cyclesSupported)
                    cycleLabel(cycle) + "  ›" else ""
                addChoice(body, if (action == SamsungTouchAction.VOLUME) {
                    if (left) localizedText("volume_down") else localizedText("volume_up")
                } else actionLabel(action), subtitle, current == action, controlsAvailable) {
                    if (!controlsAvailable) return@addChoice
                    sendAction(if (left) action else null, if (left) null else action)
                    if (action == SamsungTouchAction.NOISE_CONTROL && cyclesSupported) {
                        cycleLeft = left
                        showCyclePage()
                    }
                }
            }
            if (current == SamsungTouchAction.SPOTIFY) {
                addSection(body, localizedText("current_spotify_external_setting"), secondary)
            }
        }
        displayPage(3, localizedText("touch_and_hold"), body)
    }

    private fun showCyclePage() {
        val feature = lastState ?: return
        val body = pageBody()
        val selected = if (cycleLeft) feature.displayedLeftCycle else feature.displayedRightCycle
        addSection(body, if (cycleLeft) localizedText("left_switch_noise_control") else localizedText("right_switch_noise_control"),
            context.themeColor(android.R.attr.textColorSecondary, Color.GRAY))
        SamsungNoiseCycle.entries.forEach { cycle ->
            addChoice(body, cycleLabel(cycle), "", selected == cycle, controlsAvailable) {
                if (controlsAvailable) sendCycle(cycle)
            }
        }
        displayPage(4, localizedText("noise_control_switching_options"), body)
    }

    private fun sendCycle(selected: SamsungNoiseCycle) {
        val current = lastState ?: return
        val previous = if (cycleLeft) current.displayedLeftCycle else current.displayedRightCycle
        if (previous != selected) {
            environment.controlSender(address, SamsungControlRequest.SetTouchHoldNoiseCycle(
                if (cycleLeft) SamsungTouchSide.LEFT else SamsungTouchSide.RIGHT,
                selected,
            ))
        }
        showHoldPage()
    }

    private fun addChoice(
        parent: LinearLayout, title: String, subtitle: String,
        selected: Boolean, enabled: Boolean, onClick: () -> Unit,
    ) {
        val row = cardRow()
        val labels = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text(title, 18f, context.themeColor(android.R.attr.textColorPrimary, Color.BLACK)))
        if (subtitle.isNotEmpty()) labels.addView(text(subtitle, 13f,
            context.themeColor(android.R.attr.colorAccent, Color.BLUE)))
        row.addView(labels, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(text(if (selected) "✓" else "", 22f,
            context.themeColor(android.R.attr.colorAccent, Color.BLUE)),
            LinearLayout.LayoutParams(context.dp(32), context.dp(48)))
        row.isEnabled = enabled
        row.alpha = if (enabled) 1f else 0.45f
        row.contentDescription = title + if (selected) localizedText("selected_016815") else ""
        row.setOnClickListener { if (row.isEnabled) onClick() }
        parent.addView(row)
    }

    private fun cycleLabel(cycle: SamsungNoiseCycle?): String = when (cycle) {
        SamsungNoiseCycle.ANC_AMBIENT -> localizedText("active_noise_cancellation_ambient")
        SamsungNoiseCycle.ANC_OFF -> localizedText("active_noise_cancellation_off")
        SamsungNoiseCycle.AMBIENT_OFF -> localizedText("ambient_off")
        null -> localizedText("waiting_for_headset_response")
    }

    private fun sendMaster(enabled: Boolean) {
        val feature = lastState ?: return
        if ((!feature.touchpadLocked) == enabled) return
        environment.controlSender(address, SamsungControlRequest.SetTouchpadLock(!enabled))
        render(environment.stateProvider(address))
    }

    private fun sendGesture(gesture: SamsungTouchGesture, enabled: Boolean) {
        val row = gestureRows.firstOrNull { it.gesture == gesture } ?: return
        val feature = lastState ?: return
        if (row.value(feature) == enabled) return
        environment.controlSender(address, SamsungControlRequest.SetTouchGesture(gesture, enabled))
        render(environment.stateProvider(address))
    }

    private fun sendAction(
        left: SamsungTouchAction? = null,
        right: SamsungTouchAction? = null,
    ) {
        val feature = lastState ?: return
        val side = if (left != null) SamsungTouchSide.LEFT else SamsungTouchSide.RIGHT
        val action = left ?: right ?: return
        val previous = if (side == SamsungTouchSide.LEFT) feature.displayedLeftAction else feature.displayedRightAction
        if (previous == action) return
        environment.controlSender(address, SamsungControlRequest.SetTouchHoldAction(side, action))
    }

    private fun sendVolumeTouch(enabled: Boolean) {
        val feature = lastState ?: return
        if (feature.outsideDoubleTapEnabled == enabled) return
        environment.controlSender(address, SamsungControlRequest.SetOutsideDoubleTap(enabled))
        render(environment.stateProvider(address))
    }

    private fun renderHoldFeedback() {
        val feature = lastState ?: return
        leftActionRow.render(feature.displayedLeftAction, controlsAvailable)
        rightActionRow.render(feature.displayedRightAction, controlsAvailable)
    }


    private fun cardRow() = LinearLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(6)
        }
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(16), context.dp(9), context.dp(12), context.dp(9))
        background = GradientDrawable().apply {
            setColor(context.themeColor(android.R.attr.colorBackgroundFloating, Color.WHITE))
            cornerRadius = context.dp(18).toFloat()
        }
    }

    private fun createToggle(): CompoundButton = runCatching {
        Class.forName("miuix.slidingwidget.widget.SlidingButton", true, environment.hostClassLoader)
            .asSubclass(CompoundButton::class.java)
            .getConstructor(Context::class.java).newInstance(context)
    }.getOrElse {
        @Suppress("DEPRECATION")
        Switch(context)
    }

    private fun text(value: String, sizeSp: Float, color: Int) = TextView(context).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun actionLabel(action: SamsungTouchAction): String = when (action) {
        SamsungTouchAction.VOICE_ASSISTANT -> localizedText("voice_assistant")
        SamsungTouchAction.NOISE_CONTROL -> localizedText("switch_noise_control_9ad073")
        SamsungTouchAction.VOLUME -> localizedText("volume")
        SamsungTouchAction.SPOTIFY -> "Spotify"
    }

    private inner class ToggleRow(
        val container: WeakReference<View>,
        private val toggle: WeakReference<CompoundButton>,
    ) {
        fun render(value: Boolean, enabled: Boolean) {
            toggle.get()?.apply {
                isChecked = value
                isEnabled = enabled
            }
            container.get()?.alpha = if (enabled) 1f else 0.45f
        }
    }

    private inner class GestureRow(
        val toggle: ToggleRow,
        val gesture: SamsungTouchGesture,
        val value: SamsungBudsSettingsFeatureState.() -> Boolean,
    ) {
        fun render(feature: SamsungBudsSettingsFeatureState, enabled: Boolean) =
            toggle.render(value(feature), enabled)
    }

    private inner class ActionRow(
        private val container: WeakReference<View>,
        private val valueView: WeakReference<TextView>,
        var current: SamsungTouchAction = SamsungTouchAction.NOISE_CONTROL,
    ) {
        fun render(value: SamsungTouchAction, enabled: Boolean) {
            current = value
            // This view belongs to MiLink: module R IDs are not valid in its Resources.
            val caption = actionLabel(current) + "  ›"
            valueView.get()?.text = caption
            container.get()?.apply {
                isEnabled = enabled
                alpha = if (enabled) 1f else 0.45f
            }
        }
    }

    companion object {
        fun open(
            anchor: View,
            address: String,
            environment: MiLinkCardEnvironment,
        ): MiLinkToggleDetails = SamsungTouchControlDetails(anchor, address, environment)
    }
}

private fun Context.dp(value: Int): Int =
    (value * resources.displayMetrics.density).toInt()

private fun Context.themeColor(attribute: Int, fallback: Int): Int {
    val dark = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    return when (attribute) {
        android.R.attr.colorBackground -> if (dark) 0xFF101010.toInt() else 0xFFF5F5F5.toInt()
        android.R.attr.colorBackgroundFloating -> if (dark) 0xFF242424.toInt() else Color.WHITE
        android.R.attr.textColorPrimary -> if (dark) 0xFFF2F2F2.toInt() else 0xFF191919.toInt()
        android.R.attr.textColorSecondary -> if (dark) 0xFFA0A0A0.toInt() else 0xFF808080.toInt()
        android.R.attr.colorAccent -> 0xFF3482FF.toInt()
        else -> fallback
    }
}
