
package com.malikindustries.jarvis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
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

        const val ACTION_REARM =
            "com.malikindustries.jarvis.REARM"
    }

    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var speechService: SpeechService? = null

    private var modelLoading = false
    private var wakeTriggered = false
    private var restartPending = false
    private var serviceDestroyed = false

    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        startForeground(
            NOTIFICATION_ID,
            createNotification("Starting offline voice engine...")
        )
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            updateNotification("Microphone permission required")
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_REARM -> {
                rearmRecognition()
                return START_NOT_STICKY
            }
        }

        if (model == null && !modelLoading) {
            loadModel()
        }

        return START_STICKY
    }

    private fun loadModel() {
        modelLoading = true
        updateNotification("Loading offline voice model...")

        StorageService.unpack(
            this,
            "model-en-us",
            "model",
            object : StorageService.Callback<Model> {
                override fun onComplete(result: Model) {
                    if (serviceDestroyed) {
                        result.close()
                        return
                    }

                    model = result
                    modelLoading = false
                    startRecognition()
                }
            },
            object : StorageService.Callback<java.io.IOException> {
                override fun onComplete(error: java.io.IOException) {
                    modelLoading = false
                    updateNotification(
                        "Model loading failed: ${error.message}"
                    )
                }
            }
        )
    }

    private fun startRecognition() {
        if (serviceDestroyed || wakeTriggered) return

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            updateNotification("Microphone permission missing")
            return
        }

        try {
            releaseRecognition()

            val loadedModel = model ?: return

            val newRecognizer = Recognizer(
                loadedModel,
                16000.0f
            )

            val newSpeechService = SpeechService(
                newRecognizer,
                16000.0f
            )

            recognizer = newRecognizer
            speechService = newSpeechService

            val started = newSpeechService.startListening(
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
                        if (!wakeTriggered && !serviceDestroyed) {
                            updateNotification(
                                "Voice engine restarting..."
                            )
                            scheduleRestart()
                        }
                    }

                    override fun onTimeout() {
                        if (!wakeTriggered && !serviceDestroyed) {
                            scheduleRestart()
                        }
                    }
                }
            )

            if (started) {
                updateNotification("Listening locally • Say Hey JARVIS")
            } else {
                scheduleRestart()
            }

        } catch (e: Exception) {
            updateNotification(
                "Voice engine error: ${e.message}"
            )
            scheduleRestart()
        }
    }

    private fun checkWakePhrase(result: String) {
        if (wakeTriggered || serviceDestroyed) return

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

            if (
                clean.contains("hey jarvis") ||
                clean == "jarvis"
            ) {
                wakeTriggered = true
                restartPending = false
                handler.removeCallbacksAndMessages(null)

                releaseRecognition()

                updateNotification("Hey JARVIS detected")

                val wakeIntent = Intent(ACTION_WAKE_WORD)
                wakeIntent.setPackage(packageName)
                sendBroadcast(wakeIntent)
            }

        } catch (_: Exception) {
            // Ignore malformed recognition results.
        }
    }

    private fun rearmRecognition() {
        if (serviceDestroyed || model == null) return

        restartPending = false
        handler.removeCallbacksAndMessages(null)

        wakeTriggered = false

        updateNotification("Reactivating offline voice engine...")

        releaseRecognition()

        handler.postDelayed({
            if (!serviceDestroyed && !wakeTriggered) {
                startRecognition()
            }
        }, 1200)
    }

    private fun scheduleRestart() {
        if (restartPending || wakeTriggered || serviceDestroyed) {
            return
        }

        restartPending = true

        releaseRecognition()

        handler.postDelayed({
            restartPending = false

            if (!serviceDestroyed && !wakeTriggered) {
                startRecognition()
            }
        }, 1500)
    }

    private fun releaseRecognition() {
        try {
            speechService?.cancel()
        } catch (_: Exception) {
        }

        try {
            speechService?.shutdown()
        } catch (_: Exception) {
        }

        speechService = null

        try {
            recognizer?.close()
        } catch (_: Exception) {
        }

        recognizer = null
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
        getSystemService(NotificationManager::class.java)
            .notify(
                NOTIFICATION_ID,
                createNotification(message)
            )
    }

    override fun onDestroy() {
        serviceDestroyed = true
        handler.removeCallbacksAndMessages(null)

        releaseRecognition()

        try {
            model?.close()
        } catch (_: Exception) {
        }

        model = null

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
