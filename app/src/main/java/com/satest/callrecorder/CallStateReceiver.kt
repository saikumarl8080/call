package com.satest.callrecorder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Watches for a cellular call becoming active / ending and tells
 * RecordingService to start/stop. It never hides anything: RecordingService
 * always shows an ongoing "Recording call..." notification the whole time it
 * is recording, same as it would with a manual button - this receiver just
 * presses that button automatically instead of waiting for a tap.
 */
class CallStateReceiver : BroadcastReceiver() {

    companion object {
        // Tracks the last state we saw so we only react to transitions,
        // not to every repeated broadcast of the same state.
        @Volatile
        private var lastState: String = TelephonyManager.EXTRA_STATE_IDLE
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val previous = lastState
        lastState = state

        when (state) {
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                // Call just became active (answered incoming, or outgoing call connected).
                if (previous != TelephonyManager.EXTRA_STATE_OFFHOOK) {
                    val serviceIntent = Intent(context, RecordingService::class.java)
                        .setAction(RecordingService.ACTION_START)
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                // Call ended.
                if (previous == TelephonyManager.EXTRA_STATE_OFFHOOK) {
                    val serviceIntent = Intent(context, RecordingService::class.java)
                        .setAction(RecordingService.ACTION_STOP)
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
            }
        }
    }
}
