package com.satest.callrecorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.MediaStore
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import java.util.Date

/**
 * Foreground service that does the actual recording. It ALWAYS shows an
 * ongoing notification ("Recording call...") for as long as a recording is
 * in progress - that notification cannot be dismissed by swiping while
 * recording is active, so anyone looking at the phone's notification shade
 * during a call can see it's happening. The notification is removed only
 * once recording has actually stopped (call ended), never before.
 */
class RecordingService : Service() {

    companion object {
        const val ACTION_START = "com.satest.callrecorder.action.START"
        const val ACTION_STOP = "com.satest.callrecorder.action.STOP"

        private const val CHANNEL_ID = "call_recording_channel"
        private const val NOTIFICATION_ID = 42
    }

    private var recorder: MediaRecorder? = null
    private var currentUri: Uri? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Call recording",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Shown for the whole time a call is being recorded."
                    setShowBadge(true)
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    private fun recordingNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Recording call...")
            .setContentText("This call is being recorded.")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true) // not swipe-dismissible while recording is active
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun startRecording() {
        if (recorder != null) return // already recording

        ensureChannel()
        startForeground(NOTIFICATION_ID, recordingNotification())

        val fileName = "call_${DateFormat.format("yyyyMMdd_HHmmss", Date())}.m4a"
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/CallRecordings")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }
        val resolver = contentResolver
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
        currentUri = uri

        if (uri == null) {
            stopSelf()
            return
        }

        try {
            val pfd = resolver.openFileDescriptor(uri, "w") ?: throw IllegalStateException("no fd")
            recorder = MediaRecorder().apply {
                // Try the call-audio source first; many devices silently fall
                // back to mic-only or reject it depending on OEM/Android version.
                // If it throws, fall back to the plain microphone so the test
                // at least tells us what the device allows.
                try {
                    setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                } catch (e: Exception) {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                }
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(pfd.fileDescriptor)
                prepare()
                start()
            }
        } catch (e: Exception) {
            recorder?.release()
            recorder = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopRecording() {
        val r = recorder
        if (r != null) {
            try {
                r.stop()
            } catch (e: Exception) {
                // stop() can throw if recording never really started; ignore.
            }
            r.release()
            recorder = null

            currentUri?.let { uri ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Audio.Media.IS_PENDING, 0)
                    }
                    contentResolver.update(uri, values, null, null)
                }
            }
            currentUri = null
        }
        // Notification is removed only now, once recording has actually stopped.
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        recorder?.let {
            try { it.stop() } catch (_: Exception) {}
            it.release()
        }
        recorder = null
        super.onDestroy()
    }
}
