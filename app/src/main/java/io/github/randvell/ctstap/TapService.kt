package io.github.randvell.ctstap

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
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
 * - In fullscreen (video, games, photo viewers) the system bars are hidden and so is
 *   the zone, so it never takes taps meant for the app's own controls.
 *
 * The zone is a TYPE_ACCESSIBILITY_OVERLAY window: no "display over other apps"
 * permission and no persistent notification.
 */
class TapService : AccessibilityService() {

    private lateinit var settings: Settings
    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var zone: View? = null
    private var zoneWanted = false

    // A ROM may not report a system bar as a window at all; only treat a missing bar
    // as "fullscreen" once that bar has been seen.
    private var statusBarSeen = false
    private var navBarSeen = false

    // Touch tracking
    private var touching = false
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
        zoneWanted = computeZoneWanted()
        refreshZone()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType ?: return
        if (type != AccessibilityEvent.TYPE_WINDOWS_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) return
        updateZone()
    }

    /**
     * Adds or removes the zone to match what is on screen, but never under a finger:
     * pressing vivo's gesture bar inside an app drops both system bars from the window
     * list after about 130 ms, which looks like fullscreen and would end the hold early.
     */
    private fun updateZone() {
        if (touching) return
        val wanted = computeZoneWanted()
        if (wanted != zoneWanted) {
            zoneWanted = wanted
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

    /**
     * The zone is wanted when no keyboard is on screen and the app is not fullscreen.
     * Fullscreen shows up as a system bar (status bar at the top or navigation bar at
     * the bottom) disappearing from the window list. vivo keeps its gesture-bar window
     * even in fullscreen, so the status bar is the signal there.
     */
    private fun computeZoneWanted(): Boolean {
        val list = runCatching { windows }.getOrNull() ?: return true
        if (list.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }) return false

        val (screenWidth, screenHeight) = screenSize()
        val r = Rect()
        var statusBar = false
        var navBar = false
        for (w in list) {
            if (w.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
            w.getBoundsInScreen(r)
            if (r.width() < screenWidth / 2) continue
            if (r.top <= 0 && r.bottom < screenHeight / 3) statusBar = true
            if (r.bottom >= screenHeight && r.top > screenHeight * 2 / 3) navBar = true
        }
        if (statusBar) statusBarSeen = true
        if (navBar) navBarSeen = true
        return (statusBar || !statusBarSeen) && (navBar || !navBarSeen)
    }

    private fun screenSize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds.let { it.width() to it.height() }
        } else {
            @Suppress("DEPRECATION")
            DisplayMetrics().also { windowManager.defaultDisplay.getRealMetrics(it) }
                .let { it.widthPixels to it.heightPixels }
        }

    private fun refreshZone() {
        removeZone()
        if (zoneWanted) addZone()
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
        }
        val view = View(this)
        view.setOnTouchListener { _, e -> onZoneTouch(e, density) }
        runCatching { windowManager.addView(view, params) }
            .onSuccess { zone = view }
    }

    private fun removeZone() {
        touching = false
        disarm()
        zone?.let { runCatching { windowManager.removeView(it) } }
        zone = null
    }

    private fun onZoneTouch(e: MotionEvent, density: Float): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touching = true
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
                touchEnded()
            }
            MotionEvent.ACTION_CANCEL -> {
                disarm()
                touchEnded()
            }
        }
        return true
    }

    /** Catches up on window changes that were ignored during the touch. */
    private fun touchEnded() {
        touching = false
        handler.post { updateZone() }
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
