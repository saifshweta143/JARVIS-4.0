package com.malikindustries.jarvis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

class WakeWordService : Service() {

    companion object {
        const val CHANNEL_ID = "jarvis_wake_channel"
        const val NOTIFICATION_ID = 4001
        const val ACTION_WAKE_WORD =
            "com.malikindustries.jarvis.WAKE_WORD"
    }

    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var speechService: SpeechService? = null
    private var modelLoading = false
    private var wakeTriggered = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification("Loading offline voice engine..."))
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (model == null && !modelLoading) {
            loadModel()
        }

        return START_NOT_STICKY
    }

    private fun loadModel() {
        modelLoading = true
        updateNotification("Preparing offline voice engine...")

        StorageService.unpack(
            this,
            "model-en-us",
            "model",
            object : StorageService.Callback<Model> {
                override fun onComplete(result: Model) {
                    model = result
                    modelLoading = false
                    startRecognition()
                }
            },
            object : StorageService.Callback<java.io.IOException> {
                override fun onComplete(error: java.io.IOException) {
                    modelLoading = false
                    updateNotification("Vosk model error: ${error.message}")
                }
            }
        )
    }

    private fun startRecognition() {
        try {
            val loadedModel = model ?: return

            recognizer = Recognizer(loadedModel, 16000.0f)

            speechService = SpeechService(
                recognizer,
                16000.0f
            )

            speechService?.startListening(
                object : RecognitionListener {

                    override fun onPartialResult(hypothesis: String) {
                        checkWakePhrase(hypothesis)
                    }

                    override fun onResult(hypothesis: String) {
                        checkWakePhrase(hypothesis)
                    }

                    override fun onFinalResult(hypothesis: String) {
                        checkWakePhrase(hypothesis)
                    }

                    override fun onError(exception: Exception) {
                        updateNotification(
                            "Voice engine error: ${exception.message}"
                        )
                    }

                    override fun onTimeout() {
                    }
                }
            )

            updateNotification("Listening locally for Hey JARVIS")

        } catch (e: Exception) {
            updateNotification("Voice engine failed: ${e.message}")
        }
    }

    private fun checkWakePhrase(result: String) {
        if (wakeTriggered) return

        try {
            val json = JSONObject(result)
            val recognized = json.optString(
                "partial",
                json.optString("text", "")
            ).lowercase()

            val clean = recognized
                .replace(Regex("[^a-z ]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()

            if (clean.contains("hey jarvis")) {
                wakeTriggered = true

                speechService?.stop()

                updateNotification("Hey JARVIS detected")

                val wakeIntent = Intent(ACTION_WAKE_WORD)
                wakeIntent.setPackage(packageName)
                sendBroadcast(wakeIntent)
            }

        } catch (_: Exception) {
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Voice Listening",
                NotificationManager.IMPORTANCE_LOW
            )

            channel.description =
                "Offline JARVIS wake word detection"

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun createNotification(message: String): Notification {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("MALIK INDUSTRIES • JARVIS")
                .setContentText(message)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("MALIK INDUSTRIES • JARVIS")
                .setContentText(message)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setOngoing(true)
                .build()
        }
    }

    private fun updateNotification(message: String) {
        val manager =
            getSystemService(NotificationManager::class.java)

        manager.notify(
            NOTIFICATION_ID,
            createNotification(message)
        )
    }

    override fun onDestroy() {
        try {
            speechService?.stop()
            speechService?.shutdown()
            recognizer?.close()
            model?.close()
        } catch (_: Exception) {
        }

        speechService = null
        recognizer = null
        model = null

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
