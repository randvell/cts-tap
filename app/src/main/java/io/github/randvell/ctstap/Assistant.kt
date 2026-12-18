package io.github.randvell.ctstap

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Opens Google Circle to Search the way a Pixel launcher does: it asks the system
 * voice-interaction service to show the default assistant's session with an
 * "omni" entry point. The Google app then opens Circle to Search where it supports it.
 * The API is hidden, so it is called through HiddenApiBypass. No root needed.
 */
object Assistant {
    private const val TAG = "CtsTap"
    private const val GOOGLE = "com.google.android.googlequicksearchbox"

    // VoiceInteractionSession.SHOW_WITH_ASSIST | SHOW_WITH_SCREENSHOT | SHOW_SOURCE_ASSIST_GESTURE
    private const val SHOW_FLAGS = 1 or 2 or 4

    fun open(context: Context, settings: Settings) {
        if (settings.lens) {
            openLens(context)
        } else if (!circleToSearch()) {
            Toast.makeText(context, R.string.cts_failed, Toast.LENGTH_LONG).show()
        }
    }

    fun circleToSearch(): Boolean {
        val args = Bundle().apply {
            putLong("invocation_time_ms", SystemClock.elapsedRealtime())
            putInt("omni.entry_point", 1)
        }
        return try {
            val binder = HiddenApiBypass.invoke(
                Class.forName("android.os.ServiceManager"), null,
                "getService", "voiceinteraction"
            ) as? IBinder ?: return false
            val service = HiddenApiBypass.invoke(
                Class.forName("com.android.internal.app.IVoiceInteractionManagerService\$Stub"), null,
                "asInterface", binder
            )
            val api = Class.forName("com.android.internal.app.IVoiceInteractionManagerService")
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android 14+ added an attribution tag argument.
                HiddenApiBypass.invoke(api, service, "showSessionFromSession", null, args, SHOW_FLAGS, "cts-tap")
            } else {
                HiddenApiBypass.invoke(api, service, "showSessionFromSession", null, args, SHOW_FLAGS)
            }
            result as? Boolean ?: false
        } catch (t: Throwable) {
            Log.w(TAG, "Circle to Search call failed", t)
            false
        }
    }

    private fun openLens(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://lens"))
            .setPackage(GOOGLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.lens_failed, Toast.LENGTH_LONG).show()
        }
    }
}
