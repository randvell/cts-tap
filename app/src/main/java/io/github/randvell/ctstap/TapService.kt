package io.github.randvell.ctstap

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import kotlin.math.abs

/**
 * Keeps an invisible zone over the gesture navigation bar.
 *
 * - A short tap that stays in place, or a hold, opens Circle to Search.
 * - Swipes still belong to the system: gesture navigation reads touches through its
 *   own input monitor and cancels ours as soon as it recognises a swipe.
 * - While a keyboard is on screen the zone is removed, so it never covers keys.
 * - In fullscreen (video, games, photo viewers) the navigation bar is hidden; the zone
 *   then lets touches through, so it never takes taps meant for the app's own controls.
 *
 * The zone is a TYPE_ACCESSIBILITY_OVERLAY window: no "display over other apps"
 * permission and no persistent notification.
 */
class TapService : AccessibilityService() {

    private lateinit var settings: Settings
    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var zone: View? = null
    private var zoneParams: WindowManager.LayoutParams? = null
    private var keyboardShown = false

    // Touch tracking
    private var armed = false
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L

    private val holdRunnable = Runnable {
        if (armed) {
            armed = false
            trigger()
        }
    }

    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Settings.KEY_ZONE) refreshZone()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        settings = Settings(this)
        windowManager = getSystemService(WindowManager::class.java)
        settings.prefs.registerOnSharedPreferenceChangeListener(settingsListener)
        keyboardShown = isKeyboardShown()
        refreshZone()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType ?: return
        if (type != AccessibilityEvent.TYPE_WINDOWS_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) return
        val shown = isKeyboardShown()
        if (shown != keyboardShown) {
            keyboardShown = shown
            refreshZone()
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (::settings.isInitialized) {
            settings.prefs.unregisterOnSharedPreferenceChangeListener(settingsListener)
        }
        removeZone()
        super.onDestroy()
    }

    private fun isKeyboardShown(): Boolean =
        runCatching { windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } }
            .getOrDefault(false)

    /**
     * Follows the navigation bar: when an app hides it (fullscreen), the zone stops
     * taking touches; when the bar comes back, so does the zone.
     */
    private fun followNavigationBar(view: View, insets: WindowInsets) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val params = zoneParams ?: return
        val barShown = insets.isVisible(WindowInsets.Type.navigationBars())
        val flags = if (barShown) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (flags != params.flags) {
            params.flags = flags
            if (!barShown) disarm()
            runCatching { windowManager.updateViewLayout(view, params) }
        }
    }

    private fun refreshZone() {
        removeZone()
        if (!keyboardShown) addZone()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addZone() {
        val density = resources.displayMetrics.density
        val (wDp, hDp) = settings.zoneDp()
        val params = WindowManager.LayoutParams(
            (wDp * density).toInt(),
            (hDp * density).toInt(),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSPARENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            title = "CtsTapZone"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
        }
        val view = View(this)
        view.setOnTouchListener { _, e -> onZoneTouch(e, density) }
        view.setOnApplyWindowInsetsListener { v, insets ->
            followNavigationBar(v, insets)
            insets
        }
        runCatching { windowManager.addView(view, params) }
            .onSuccess { zone = view; zoneParams = params }
    }

    private fun removeZone() {
        disarm()
        zone?.let { runCatching { windowManager.removeView(it) } }
        zone = null
        zoneParams = null
    }

    private fun onZoneTouch(e: MotionEvent, density: Float): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                armed = true
                downX = e.rawX
                downY = e.rawY
                downTime = e.eventTime
                if (settings.hold) handler.postDelayed(holdRunnable, settings.holdMs.toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = SLOP_DP * density
                if (armed && (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop)) disarm()
            }
            MotionEvent.ACTION_UP -> {
                val wasTap = armed && settings.tap && e.eventTime - downTime <= TAP_MAX_MS
                disarm()
                if (wasTap) trigger()
            }
            MotionEvent.ACTION_CANCEL -> disarm()
        }
        return true
    }

    private fun disarm() {
        armed = false
        handler.removeCallbacks(holdRunnable)
    }

    private fun trigger() {
        if (settings.haptic) {
            zone?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        Assistant.open(this, settings)
    }

    private companion object {
        const val SLOP_DP = 14
        const val TAP_MAX_MS = 400L
    }
}
