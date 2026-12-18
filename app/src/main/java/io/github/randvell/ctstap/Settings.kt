package io.github.randvell.ctstap

import android.content.Context
import android.content.SharedPreferences

/** User settings, shared by the settings screen and the service. */
class Settings(context: Context) {
    val prefs: SharedPreferences =
        context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var tap: Boolean
        get() = prefs.getBoolean(KEY_TAP, true)
        set(v) = prefs.edit().putBoolean(KEY_TAP, v).apply()

    var hold: Boolean
        get() = prefs.getBoolean(KEY_HOLD, true)
        set(v) = prefs.edit().putBoolean(KEY_HOLD, v).apply()

    var holdMs: Int
        get() = prefs.getInt(KEY_HOLD_MS, 500)
        set(v) = prefs.edit().putInt(KEY_HOLD_MS, v).apply()

    /** 0 small, 1 medium, 2 large. */
    var zoneSize: Int
        get() = prefs.getInt(KEY_ZONE, 1)
        set(v) = prefs.edit().putInt(KEY_ZONE, v).apply()

    var lens: Boolean
        get() = prefs.getBoolean(KEY_LENS, false)
        set(v) = prefs.edit().putBoolean(KEY_LENS, v).apply()

    var haptic: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC, true)
        set(v) = prefs.edit().putBoolean(KEY_HAPTIC, v).apply()

    /** Zone size in dp, width to height. */
    fun zoneDp(): Pair<Int, Int> = when (zoneSize) {
        0 -> 100 to 20
        2 -> 200 to 32
        else -> 140 to 24
    }

    companion object {
        const val KEY_TAP = "tap"
        const val KEY_HOLD = "hold"
        const val KEY_HOLD_MS = "hold_ms"
        const val KEY_ZONE = "zone_size"
        const val KEY_LENS = "lens"
        const val KEY_HAPTIC = "haptic"
        val HOLD_OPTIONS = intArrayOf(300, 500, 700)
    }
}
