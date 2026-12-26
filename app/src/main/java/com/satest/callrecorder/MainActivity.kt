package com.satest.callrecorder

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private val requiredPermissions = mutableListOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.READ_PHONE_STATE
    ).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            updateStatus(results.values.all { it })
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val missing = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        } else {
            updateStatus(true)
        }
    }

    private fun updateStatus(allGranted: Boolean) {
        val status = findViewById<TextView>(R.id.statusText)
        status.text = if (allGranted) {
            "Ready. When a call connects, recording starts automatically.\n\n" +
                "A \"Recording call...\" notification stays visible the whole " +
                "time. It clears once the call ends and the file is saved to " +
                "Music/CallRecordings (visible in your file manager).\n\n" +
                "IMPORTANT: this only works for normal cellular calls. It does " +
                "not and cannot capture IMO/WhatsApp/VoIP audio."
        } else {
            "Permissions are required for this test app to work. Please grant " +
                "microphone and phone-state access."
        }
    }
}
