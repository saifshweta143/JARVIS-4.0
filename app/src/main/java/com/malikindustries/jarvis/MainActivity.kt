package com.malikindustries.jarvis

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    companion object {
        private const val PERMISSION_REQUEST = 101
        private const val WORKER_URL =
            "https://malik-industries-jarvis-4.sm7297875.workers.dev"
    }

    private lateinit var status: TextView
    private lateinit var output: TextView
    private lateinit var input: EditText
    private lateinit var authPanel: LinearLayout
    private lateinit var chatPanel: LinearLayout
    private lateinit var manualCode: EditText
    private lateinit var authInfo: TextView
    private lateinit var verifyButton: Button
    private lateinit var hologram: HologramView

    private var tts: TextToSpeech? = null
    private var speech: SpeechRecognizer? = null

    private var ttsReady = false
    private var permissionGranted = false
    private var receiverRegistered = false
    private var isAuthenticated = false
    private var wakeServiceStarted = false
    private var voiceWakeCycle = false
    private var hologramRotating = true

    private var ownerCodeValue = ""

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!isAuthenticated) return

            voiceWakeCycle = true
            status.text = "JARVIS ACTIVATED"

            handler.postDelayed({
                if (isAuthenticated) startListening()
            }, 700)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(3, 10, 18)
        window.navigationBarColor = Color.rgb(3, 10, 18)

        tts = TextToSpeech(this, this)

        buildInterface()
        registerWakeReceiver()
        checkPermissions()
    }

    private fun buildInterface() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.rgb(3, 10, 18))

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(18, 20, 18, 24)
        }

        scroll.addView(root)

        val heading = TextView(this).apply {
            text = "MALIK INDUSTRIES"
            textSize = 23f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
        }
        root.addView(heading)

        val subtitle = TextView(this).apply {
            text = "J.A.R.V.I.S. 4.0"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(subtitle)

        status = TextView(this).apply {
            text = "SYSTEM INITIALIZING..."
            textSize = 13f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 12)
        }
        root.addView(status)

        hologram = HologramView(this)
        root.addView(
            hologram,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                300
            )
        )

        val hologramControls = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        val rotateButton = Button(this).apply {
            text = "PAUSE / RESUME"
            setOnClickListener {
                hologramRotating = !hologramRotating
                hologram.setAutoRotate(hologramRotating)
            }
        }

        val resetButton = Button(this).apply {
            text = "RESET VIEW"
            setOnClickListener {
                hologram.resetView()
            }
        }

        hologramControls.addView(rotateButton)
        hologramControls.addView(resetButton)
        root.addView(hologramControls)

        authPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 22, 0, 12)
        }

        val authTitle = TextView(this).apply {
            text = "OWNER AUTHENTICATION"
            textSize = 18f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
        }
        authPanel.addView(authTitle)

        authInfo = TextView(this).apply {
            text = "Enter your owner access code."
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 12)
        }
        authPanel.addView(authInfo)

        manualCode = EditText(this).apply {
            hint = "Enter owner access code"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            inputType =
                InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }

        authPanel.addView(
            manualCode,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        verifyButton = Button(this).apply {
            text = "VERIFY ACCESS"
            setOnClickListener {
                verifyAccessCode(manualCode.text.toString())
            }
        }

        authPanel.addView(verifyButton)
        root.addView(authPanel)

        chatPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 20, 0, 12)
            visibility = View.GONE
        }

        val chatTitle = TextView(this).apply {
            text = "JARVIS COMMUNICATION"
            textSize = 17f
            setTextColor(Color.CYAN)
            gravity = Gravity.CENTER
        }
        chatPanel.addView(chatTitle)

        output = TextView(this).apply {
            text = "Good day, Sir. JARVIS is ready."
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(12, 16, 12, 16)
            minHeight = 120
        }

        chatPanel.addView(
            output,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        input = EditText(this).apply {
            hint = "Type your command..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
        }
        chatPanel.addView(input)

        val buttons = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        val sendButton = Button(this).apply {
            text = "SEND"
            setOnClickListener {
                val command = input.text.toString().trim()
                if (command.isNotEmpty()) {
                    input.text.clear()
                    askJarvis(command)
                }
            }
        }

        val micButton = Button(this).apply {
            text = "VOICE"
            setOnClickListener {
                if (isAuthenticated && permissionGranted) {
                    voiceWakeCycle = wakeServiceStarted
                    startListening()
                } else {
                    status.text = "MICROPHONE PERMISSION REQUIRED"
                }
            }
        }

        buttons.addView(sendButton)
        buttons.addView(micButton)
        chatPanel.addView(buttons)

        root.addView(chatPanel)
        setContentView(scroll)
    }

    // PART 1 COMPLETE — CONTINUE PART 2 BELOW
    private fun checkPermissions() {
        val missing = mutableListOf<String>()

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        } else {
            permissionGranted = true
        }

        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (missing.isNotEmpty()) {
            requestPermissions(
                missing.toTypedArray(),
                PERMISSION_REQUEST
            )
        } else {
            status.text = "OWNER LOGIN REQUIRED"
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == PERMISSION_REQUEST) {
            permissionGranted =
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

            status.text = if (permissionGranted) {
                "OWNER LOGIN REQUIRED"
            } else {
                "MICROPHONE PERMISSION DENIED"
            }
        }
    }

    // MANUAL OWNER AUTHENTICATION

    private fun verifyAccessCode(code: String) {
        if (code.isBlank() || isAuthenticated) return

        verifyButton.isEnabled = false
        manualCode.isEnabled = false
        authInfo.text = "Verifying owner access..."
        status.text = "AUTHENTICATING..."

        executor.execute {
            var connection: HttpURLConnection? = null

            try {
                connection =
                    URL("$WORKER_URL/api/verify")
                        .openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.doOutput = true

                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )

                val body = JSONObject()
                    .put("code", code)
                    .put("mode", "manual")
                    .toString()

                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }

                val responseCode = connection.responseCode

                val stream = if (responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val responseText = stream?.bufferedReader()?.use {
                    it.readText()
                } ?: "{}"

                val response = JSONObject(responseText)

                val verified =
                    response.optBoolean("ok", false) &&
                    responseCode in 200..299

                runOnUiThread {
                    if (verified) {
                        ownerCodeValue = code
                        isAuthenticated = true

                        authPanel.visibility = View.GONE
                        chatPanel.visibility = View.VISIBLE
                        manualCode.text.clear()

                        status.text = "ACCESS GRANTED"
                        output.text =
                            "Owner verified. JARVIS is coming online."

                        speak(
                            "Access granted. Good day, Sir. JARVIS is now online.",
                            "AUTH_SUCCESS"
                        )
                    } else {
                        verifyButton.isEnabled = true
                        manualCode.isEnabled = true
                        manualCode.text.clear()

                        authInfo.text =
                            if (responseCode == 429) {
                                "Too many attempts. Please wait and try again."
                            } else {
                                "Access denied, Sir. Please try again."
                            }

                        status.text = "ACCESS DENIED"

                        speak(
                            "Access denied, Sir. Please try again.",
                            "AUTH_FAILURE"
                        )
                    }
                }

            } catch (e: Exception) {
                runOnUiThread {
                    verifyButton.isEnabled = true
                    manualCode.isEnabled = true

                    authInfo.text =
                        "Connection error. Check internet and try again."

                    status.text = "CONNECTION ERROR"
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    // WAKE WORD RECEIVER

    private fun registerWakeReceiver() {
        val filter = IntentFilter(
            WakeWordService.ACTION_WAKE_WORD
        )

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                wakeReceiver,
                filter,
                Context.RECEIVER_NOT_EXPORTED
            )
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(wakeReceiver, filter)
        }

        receiverRegistered = true
    }

    private fun startWakeService() {
        if (!isAuthenticated || !permissionGranted) return

        try {
            val serviceIntent = Intent(
                this,
                WakeWordService::class.java
            )

            ContextCompat.startForegroundService(
                this,
                serviceIntent
            )

            wakeServiceStarted = true
            status.text = "JARVIS ONLINE • SAY HEY JARVIS"

        } catch (e: Exception) {
            status.text = "WAKE SERVICE ERROR: ${e.message}"
        }
    }

    private fun rearmWakeService() {
        if (!isAuthenticated || !wakeServiceStarted) return

        try {
            val serviceIntent = Intent(
                this,
                WakeWordService::class.java
            ).apply {
                action = WakeWordService.ACTION_REARM
            }

            ContextCompat.startForegroundService(
                this,
                serviceIntent
            )

            status.text = "LISTENING LOCALLY • HEY JARVIS"

        } catch (e: Exception) {
            status.text = "WAKE SERVICE RESTART ERROR"
        }
    }

    private fun finishVoiceCycle() {
        if (voiceWakeCycle && isAuthenticated) {
            voiceWakeCycle = false
            rearmWakeService()
        }
    }

    // NORMAL VOICE COMMAND RECOGNITION

    private fun startListening() {
        if (!isAuthenticated || !permissionGranted) return

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "SPEECH RECOGNITION NOT AVAILABLE"
            finishVoiceCycle()
            return
        }

        try {
            speech?.cancel()
            speech?.destroy()

            speech = SpeechRecognizer.createSpeechRecognizer(this)

            speech?.setRecognitionListener(
                object : RecognitionListener {

                    override fun onReadyForSpeech(params: Bundle?) {
                        status.text = "LISTENING..."
                    }

                    override fun onBeginningOfSpeech() {
                        status.text = "VOICE DETECTED"
                    }

                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        status.text = "PROCESSING VOICE..."
                    }

                    override fun onError(error: Int) {
                        status.text = "VOICE ERROR: $error"
                        finishVoiceCycle()
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(
                            SpeechRecognizer.RESULTS_RECOGNITION
                        )

                        val command = matches?.firstOrNull()?.trim()

                        if (!command.isNullOrBlank()) {
                            askJarvis(command)
                        } else {
                            status.text = "NO VOICE COMMAND DETECTED"
                            finishVoiceCycle()
                        }
                    }

                    override fun onPartialResults(
                        partialResults: Bundle?
                    ) {}

                    override fun onEvent(
                        eventType: Int,
                        params: Bundle?
                    ) {}
                }
            )

            val recognitionIntent = Intent(
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
            ).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    "hi-IN"
                )
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
                    "hi-IN"
                )
                putExtra(
                    RecognizerIntent.EXTRA_PARTIAL_RESULTS,
                    true
                )
                putExtra(
                    RecognizerIntent.EXTRA_MAX_RESULTS,
                    3
                )
            }

            speech?.startListening(recognitionIntent)

        } catch (e: Exception) {
            status.text = "VOICE START ERROR: ${e.message}"
            finishVoiceCycle()
        }
    }

    // PART 2 COMPLETE — CONTINUE PART 3 BELOW
    // GEMINI AI THROUGH CLOUDFLARE WORKER

    private fun askJarvis(message: String) {
        if (!isAuthenticated || ownerCodeValue.isBlank()) return

        status.text = "JARVIS THINKING..."
        output.text = "Processing: $message"

        executor.execute {
            var connection: HttpURLConnection? = null

            try {
                connection =
                    URL("$WORKER_URL/api/chat")
                        .openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 20000
                connection.readTimeout = 60000
                connection.doOutput = true

                connection.setRequestProperty(
                    "Content-Type",
                    "application/json"
                )

                connection.setRequestProperty(
                    "X-Jarvis-Access-Code",
                    ownerCodeValue
                )

                val body = JSONObject()
                    .put("message", message)
                    .toString()

                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }

                val responseCode = connection.responseCode

                val stream = if (responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

                val responseText = stream?.bufferedReader()?.use {
                    it.readText()
                } ?: "{}"

                val response = JSONObject(responseText)

                if (responseCode !in 200..299) {
                    throw Exception(
                        response.optString(
                            "error",
                            "Worker request failed"
                        )
                    )
                }

                val reply = response.optString(
                    "reply",
                    "Sorry Sir, I could not process that."
                )

                runOnUiThread {
                    output.text = reply
                    status.text = "JARVIS ONLINE"
                    speak(reply, "JARVIS_REPLY")
                }

            } catch (e: Exception) {
                runOnUiThread {
                    val errorMessage =
                        "Sorry Sir, connection error. ${e.message ?: ""}"

                    output.text = errorMessage
                    status.text = "AI CONNECTION ERROR"

                    speak(errorMessage, "JARVIS_REPLY")
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    // TEXT TO SPEECH

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            ttsReady = true

            tts?.language = Locale("en", "IN")
            tts?.setSpeechRate(0.95f)

            tts?.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {

                    override fun onStart(utteranceId: String?) {}

                    override fun onDone(utteranceId: String?) {
                        handler.post {
                            when (utteranceId) {
                                "AUTH_SUCCESS" -> startWakeService()
                                "JARVIS_REPLY" -> finishVoiceCycle()
                            }
                        }
                    }

                    override fun onError(utteranceId: String?) {
                        handler.post {
                            when (utteranceId) {
                                "AUTH_SUCCESS" -> startWakeService()
                                "JARVIS_REPLY" -> finishVoiceCycle()
                            }
                        }
                    }
                }
            )

        } else {
            ttsReady = false
        }
    }

    private fun speak(
        message: String,
        utteranceId: String = "JARVIS_REPLY"
    ) {
        if (!ttsReady || tts == null) {
            if (utteranceId == "AUTH_SUCCESS") {
                startWakeService()
            } else if (utteranceId == "JARVIS_REPLY") {
                finishVoiceCycle()
            }
            return
        }

        tts?.speak(
            message,
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId
        )
    }

    // ACTIVITY CLEANUP

    override fun onDestroy() {
        try {
            speech?.cancel()
            speech?.destroy()
            speech = null
        } catch (_: Exception) {
        }

        if (receiverRegistered) {
            try {
                unregisterReceiver(wakeReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }

        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
        } catch (_: Exception) {
        }

        handler.removeCallbacksAndMessages(null)
        executor.shutdownNow()

        // Keep foreground wake service running.
        super.onDestroy()
    }
}

// MAINACTIVITY FILE END
