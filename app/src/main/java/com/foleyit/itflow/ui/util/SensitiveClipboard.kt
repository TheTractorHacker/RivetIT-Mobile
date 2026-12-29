package com.foleyit.itflow.ui.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import java.util.UUID

/**
 * Copies to the clipboard and clears passwords again after a minute. The timer outlives the screen:
 * a Handler covers the running app and an alarm covers a frozen or killed process.
 */
object SensitiveClipboard {
    private const val CLEAR_AFTER_MS = 60_000L
    private const val EXTRA_TOKEN = "clip_token"
    // Lazy so that JVM unit tests can use shouldClear without an Android looper.
    private val handler by lazy { Handler(Looper.getMainLooper()) }

    fun copy(context: Context, label: String, value: String, sensitive: Boolean) {
        val app = context.applicationContext
        // Whatever was copied before is being replaced, so its pending clear no longer applies.
        handler.removeCallbacksAndMessages(null)
        app.getSystemService(AlarmManager::class.java).cancel(clearIntent(app, ""))

        // The label carries a random token so the clip can be recognised without keeping the password.
        val token = if (sensitive) "$label ${UUID.randomUUID()}" else label
        val clip = ClipData.newPlainText(token, value)
        if (sensitive) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        app.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)

        if (sensitive) {
            handler.postDelayed({ clearIfOurs(app, token) }, CLEAR_AFTER_MS)
            app.getSystemService(AlarmManager::class.java).set(
                AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + CLEAR_AFTER_MS,
                clearIntent(app, token),
            )
        }
    }

    internal fun clearIfOurs(context: Context, token: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val current = clipboard.primaryClipDescription?.label?.toString()
        if (shouldClear(current, token)) clipboard.clearPrimaryClip()
    }

    /**
     * Android hides the clipboard from apps in the background ([currentLabel] is null), though they may
     * still clear it. Clear then too: losing a later copy is better than leaving a password behind.
     */
    fun shouldClear(currentLabel: String?, token: String): Boolean =
        currentLabel == null || currentLabel == token

    internal fun tokenFrom(intent: Intent): String? = intent.getStringExtra(EXTRA_TOKEN)

    private fun clearIntent(context: Context, token: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ClipboardClearReceiver::class.java).putExtra(EXTRA_TOKEN, token),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

class ClipboardClearReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SensitiveClipboard.tokenFrom(intent)?.let { SensitiveClipboard.clearIfOurs(context, it) }
    }
}
