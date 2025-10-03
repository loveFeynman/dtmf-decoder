package com.example.dtmf

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var capture: DtmfCapture
    private lateinit var statusText: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button

    private val requestPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCapture()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        startButton = findViewById(R.id.startButton)
        stopButton = findViewById(R.id.stopButton)

        capture = DtmfCapture(onDigit = { digit ->
            runOnUiThread {
                val current = statusText.text.toString()
                statusText.text = if (current == getString(R.string.no_digits)) "$digit" else current + digit
            }
        })

        startButton.setOnClickListener { ensurePermissionAndStart() }
        stopButton.setOnClickListener { capture.stop() }
    }

    private fun ensurePermissionAndStart() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) startCapture() else requestPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startCapture() {
        statusText.text = getString(R.string.no_digits)
        capture.start()
    }

    override fun onStop() {
        capture.stop()
        super.onStop()
    }
}


