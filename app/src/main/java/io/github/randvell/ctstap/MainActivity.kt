package io.github.randvell.ctstap

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.CompoundButton
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** Settings screen, built in code to keep the app free of extra libraries. */
class MainActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var status: TextView
    private lateinit var statusHint: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(20)
            setPadding(p, p, p, p)
        }
        // Edge-to-edge on Android 15: keep content clear of the system bars.
        root.setOnApplyWindowInsetsListener { v, insets ->
            val p = dp(20)
            v.setPadding(
                p + insets.systemWindowInsetLeft,
                p + insets.systemWindowInsetTop,
                p + insets.systemWindowInsetRight,
                p + insets.systemWindowInsetBottom
            )
            insets
        }

        root.addView(text(getString(R.string.app_name), 26f, bold = true))
        status = text("", 18f, bold = true).also { root.addView(it, margins(top = 12)) }
        statusHint = text("", 15f).also { root.addView(it) }

        root.addView(button(R.string.btn_accessibility) {
            open(Intent(SystemSettings.ACTION_ACCESSIBILITY_SETTINGS))
        }, margins(top = 12))
        root.addView(button(R.string.btn_assistant) {
            if (!open(Intent(SystemSettings.ACTION_VOICE_INPUT_SETTINGS))) {
                open(Intent(SystemSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            }
        })
        root.addView(button(R.string.btn_test) { Assistant.open(this, settings) })

        root.addView(header(R.string.section_trigger))
        root.addView(switch(R.string.opt_tap, settings.tap) { settings.tap = it })
        root.addView(switch(R.string.opt_hold, settings.hold) { settings.hold = it })

        root.addView(header(R.string.section_hold_time))
        val holdLabels = Settings.HOLD_OPTIONS.map { "$it ms" }
        root.addView(radios(holdLabels, Settings.HOLD_OPTIONS.indexOf(settings.holdMs).coerceAtLeast(0)) {
            settings.holdMs = Settings.HOLD_OPTIONS[it]
        })

        root.addView(header(R.string.section_zone))
        root.addView(radios(
            listOf(getString(R.string.zone_small), getString(R.string.zone_medium), getString(R.string.zone_large)),
            settings.zoneSize
        ) { settings.zoneSize = it })

        root.addView(header(R.string.section_action))
        root.addView(radios(
            listOf(getString(R.string.action_cts), getString(R.string.action_lens)),
            if (settings.lens) 1 else 0
        ) { settings.lens = it == 1 })

        root.addView(header(0))
        root.addView(switch(R.string.opt_haptic, settings.haptic) { settings.haptic = it })

        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        root.addView(text(getString(R.string.about, version), 13f).apply { alpha = 0.6f }, margins(top = 24))

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        val on = serviceEnabled()
        status.setText(if (on) R.string.status_on else R.string.status_off)
        statusHint.setText(if (on) R.string.status_on_hint else R.string.status_off_hint)
    }

    private fun serviceEnabled(): Boolean {
        val am = getSystemService(AccessibilityManager::class.java)
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun open(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    // ── tiny view helpers ──────────────────────────────────────────────────

    private fun dp(v: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun margins(top: Int = 0) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = dp(top) }

    private fun text(s: String, sizeSp: Float, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = sizeSp
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun header(res: Int): View =
        if (res == 0) View(this).apply { minimumHeight = dp(16) }
        else text(getString(res), 14f, bold = true).apply {
            alpha = 0.7f
            setPadding(0, dp(20), 0, dp(4))
        }

    private fun button(res: Int, onClick: () -> Unit) = Button(this).apply {
        setText(res)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setOnClickListener { onClick() }
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun switch(res: Int, checked: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        setText(res)
        textSize = 16f
        isChecked = checked
        setPadding(0, dp(8), 0, dp(8))
        setOnCheckedChangeListener { _: CompoundButton, v: Boolean -> onChange(v) }
    }

    private fun radios(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) =
        RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            labels.forEachIndexed { i, label ->
                addView(RadioButton(this@MainActivity).apply {
                    id = View.generateViewId()
                    text = label
                    textSize = 16f
                    isChecked = i == selected
                    setOnClickListener { onSelect(i) }
                })
            }
        }
}
