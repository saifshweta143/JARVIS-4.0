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
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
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
    private var conversationActive = false

private val conversationTimeout = Runnable {
    conversationActive = false

    speech?.cancel()
    status.text = "HEY JARVIS ACTIVE"

    rearmWakeService()
}

private fun resetConversationTimer() {
    handler.removeCallbacks(conversationTimeout)

    handler.postDelayed(
        conversationTimeout,
        5 * 60 * 1000L
    )
}

    private var ownerCodeValue = ""

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == WakeWordService.ACTION_WAKE_WORD) {
                if (!isAuthenticated) return

                voiceWakeCycle = true
                conversationActive = true
resetConversationTimer()
                status.text = "JARVIS ACTIVATED"

                handler.postDelayed({
                    if (isAuthenticated) startListening()
                }, 700)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(3, 9, 18)
        window.navigationBarColor = Color.rgb(3, 9, 18)

        tts = TextToSpeech(this, this)

        buildInterface()
        registerWakeReceiver()
        checkPermissions()
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 25, 20, 25)
            setBackgroundColor(Color.rgb(3, 9, 18))
        }

        val scroll = ScrollView(this).apply {
    isFillViewport = true
    isVerticalScrollBarEnabled = false
}

scroll.addView(
    root,
    ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT
    )
)

        val brand = makeText("MALIK INDUSTRIES", 18f, Color.CYAN)
        brand.gravity = Gravity.CENTER
        root.addView(brand)

        val heading = makeText("J.A.R.V.I.S. 4.0", 30f, Color.WHITE)
        heading.gravity = Gravity.CENTER
        root.addView(heading)

        status = makeText("SYSTEM INITIALIZING...", 14f, Color.CYAN)
        status.gravity = Gravity.CENTER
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
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val pauseButton = makeButton("PAUSE")
        pauseButton.setOnClickListener {
            hologram.setAutoRotate(false)
            status.text = "HOLOGRAM PAUSED"
        }

        val resetButton = makeButton("RESET VIEW")
        resetButton.setOnClickListener {
            hologram.resetView()
            hologram.setAutoRotate(true)
            status.text = "HOLOGRAM RESET"
        }

        hologramControls.addView(pauseButton, weightParams())
        hologramControls.addView(resetButton, weightParams())
        root.addView(hologramControls)

        authPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 25, 0, 10)
        }

        authInfo = makeText(
            "OWNER AUTHENTICATION REQUIRED",
            15f,
            Color.CYAN
        )
        authPanel.addView(authInfo)

        manualCode = EditText(this).apply {
            hint = "Enter manual owner access code"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            inputType =
                InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        authPanel.addView(manualCode)

        verifyButton = makeButton("VERIFY ACCESS")
        verifyButton.setOnClickListener {
            verifyAccessCode()
        }
        authPanel.addView(verifyButton)

        root.addView(authPanel)

        chatPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 20, 0, 10)
        }

        output = makeText("JARVIS ONLINE", 16f, Color.WHITE)
        output.setPadding(5, 15, 5, 15)
        chatPanel.addView(output)

        input = EditText(this).apply {
            hint = "Speak or type your command..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
        }
        chatPanel.addView(input)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val sendButton = makeButton("SEND")
        sendButton.setOnClickListener {
            val message = input.text.toString().trim()
            if (message.isNotEmpty()) {
                input.text.clear()
                askJarvis(message)
            }
        }

        val voiceButton = makeButton("VOICE")
        voiceButton.setOnClickListener {
            if (isAuthenticated) {
                voiceWakeCycle = false
                startListening()
            }
        }

        actions.addView(sendButton, weightParams())
        actions.addView(voiceButton, weightParams())
        chatPanel.addView(actions)

        root.addView(chatPanel)
        setContentView(scroll)
    }

    private fun makeText(
        value: String,
        size: Float,
        color: Int
    ): TextView {
        return TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            setPadding(5, 8, 5, 8)
        }
    }

    private fun makeButton(value: String): Button {
        return Button(this).apply {
            text = value
            setTextColor(Color.CYAN)
            setBackgroundColor(Color.rgb(10, 35, 50))
        }
    }

    private fun weightParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            1f
        ).apply {
            setMargins(4, 5, 4, 5)
        }
    }
    private fun checkPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO
        )

        if (Build.VERSION.SDK_INT >= 33) {
            permissions.add(
                Manifest.permission.POST_NOTIFICATIONS
            )
        }

        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(
                this,
                it
            ) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isNotEmpty()) {
            requestPermissions(
                missing.toTypedArray(),
                PERMISSION_REQUEST
            )
        } else {
            permissionGranted = true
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
                "MICROPHONE READY"
            } else {
                "MICROPHONE PERMISSION REQUIRED"
            }
        }
    }

    private fun verifyAccessCode() {
        val code = manualCode.text.toString().trim()

        if (code.isBlank()) {
            authInfo.text = "ENTER OWNER ACCESS CODE"
            return
        }

        verifyButton.isEnabled = false
        authInfo.text = "VERIFYING OWNER..."

        executor.execute {
            var connection: HttpURLConnection? = null

            try {
                connection =
                    URL("$WORKER_URL/api/verify")
                        .openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 20000
                connection.readTimeout = 30000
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
                    it.write(body.toByteArray())
                }

                val responseCode = connection.responseCode

                val stream =
                    if (responseCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }

                val response = stream?.bufferedReader()
                    ?.use { it.readText() }
                    ?: "{}"

                val json = JSONObject(response)

                val success =
                    responseCode in 200..299 &&
                    json.optBoolean("ok", false)

                runOnUiThread {
                    verifyButton.isEnabled = true

                    if (success) {
                        ownerCodeValue = code
                        isAuthenticated = true

                        authPanel.visibility = View.GONE
                        chatPanel.visibility = View.VISIBLE

                        status.text = "ACCESS GRANTED"
                        output.text =
                            "JARVIS online. How may I assist you?"

                        speak(
                            "Access granted. Good day, Sir. JARVIS is now online.",
                            "AUTH_SUCCESS"
                        )
                    } else {
                        authInfo.text = "ACCESS DENIED"
                        manualCode.text.clear()
                    }
                }

            } catch (e: Exception) {
                runOnUiThread {
                    verifyButton.isEnabled = true
                    authInfo.text = "CONNECTION ERROR"
                    status.text = "SERVER CONNECTION FAILED"
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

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
        if (wakeServiceStarted) return

        try {
            val intent = Intent(
                this,
                WakeWordService::class.java
            )

            ContextCompat.startForegroundService(
                this,
                intent
            )

            wakeServiceStarted = true
            status.text = "HEY JARVIS ACTIVE"

        } catch (e: Exception) {
            wakeServiceStarted = false
            status.text = "WAKE SERVICE ERROR"
        }
    }

    private fun rearmWakeService() {
        if (!isAuthenticated || !wakeServiceStarted) return

        try {
            val intent = Intent(
                this,
                WakeWordService::class.java
            ).apply {
                action = WakeWordService.ACTION_REARM
            }

            startService(intent)

        } catch (_: Exception) {
        }
    }

    private fun finishVoiceCycle() {
        if (voiceWakeCycle && isAuthenticated) {
            voiceWakeCycle = false

            handler.postDelayed({
                rearmWakeService()
                status.text = "HEY JARVIS ACTIVE"
            }, 700)
        }
    }
    private fun startListening() {
        if (!isAuthenticated || !permissionGranted) return

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "SPEECH RECOGNITION UNAVAILABLE"
            finishVoiceCycle()
            return
        }

        try {
            speech?.destroy()

            speech = SpeechRecognizer.createSpeechRecognizer(this)

            speech?.setRecognitionListener(
                object : RecognitionListener {

                    override fun onReadyForSpeech(params: Bundle?) {
                        status.text = "LISTENING..."
                    }

                    override fun onBeginningOfSpeech() {
                        status.text = "HEARING YOU..."
                    }

                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        status.text = "PROCESSING VOICE..."
                    }

                    override fun onError(error: Int) {
    if (conversationActive) {
        status.text = "LISTENING AGAIN..."

        handler.postDelayed({
            if (conversationActive) {
                startListening()
            }
        }, 1000)
    } else {
        status.text = "VOICE INPUT ERROR: $error"
        finishVoiceCycle()
    }
                    }

                    override fun onResults(results: Bundle?) {
                        val matches =
                            results?.getStringArrayList(
                                SpeechRecognizer.RESULTS_RECOGNITION
                            )

                        val command = matches?.firstOrNull()

                        if (!command.isNullOrBlank()) {
                            askJarvis(command)
                        } else {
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

            val intent = Intent(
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

                putExtra(
                    "android.speech.extra.LANGUAGE_DETECTION_ALLOWED",
                    true
                )

                putExtra(
                    "android.speech.extra.LANGUAGE_SWITCH_ALLOWED",
                    true
                )
            }

            speech?.startListening(intent)

        } catch (e: Exception) {
            status.text = "VOICE START FAILED"
            finishVoiceCycle()
        }
    }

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
                    it.write(body.toByteArray())
                }

                val responseCode = connection.responseCode

                val stream =
                    if (responseCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }

                val response = stream?.bufferedReader()
                    ?.use { it.readText() }
                    ?: "{}"

                if (responseCode !in 200..299) {
                    throw Exception("Server error $responseCode")
                }

                val json = JSONObject(response)

                val reply = json.optString(
                    "reply",
                    "I could not generate a response."
                ).ifBlank {
                    "I could not generate a response."
                }

                runOnUiThread {
                    output.text = reply
                    status.text = "JARVIS ONLINE"
                    speak(reply, "JARVIS_REPLY")
                }

            } catch (e: Exception) {
                runOnUiThread {
                    val error =
                        "Connection error. Please try again."

                    output.text = error
                    status.text = "CONNECTION ERROR"
                    speak(error, "JARVIS_REPLY")
                }
            } finally {
                connection?.disconnect()
            }
        }
    }
    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            ttsReady = true

            tts?.setSpeechRate(0.95f)

            tts?.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {

                    override fun onStart(utteranceId: String?) {}

                    override fun onDone(utteranceId: String?) {
                        runOnUiThread {
                            when (utteranceId) {
                                "AUTH_SUCCESS" -> startWakeService()
                                "JARVIS_REPLY" -> {
    if (conversationActive) {
        resetConversationTimer()

        handler.postDelayed({
            if (conversationActive) {
                startListening()
            }
        }, 500)
    } else {
        finishVoiceCycle()
    }
                                }
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        runOnUiThread {
                            when (utteranceId) {
                                "AUTH_SUCCESS" -> startWakeService()
                                "JARVIS_REPLY" -> finishVoiceCycle()
                            }
                        }
                    }
                }
            )

            tts?.language = Locale("en", "IN")

        } else {
            status.text = "VOICE ENGINE INITIALIZATION FAILED"
        }
    }

    private fun speak(
        message: String,
        utteranceId: String = "JARVIS_REPLY"
    ) {
        if (!ttsReady) {
            if (utteranceId == "AUTH_SUCCESS") {
                startWakeService()
            } else {
                finishVoiceCycle()
            }
            return
        }

        val hindiCharacters = message.count {
            it in '\u0900'..'\u097F'
        }

        val englishCharacters = message.count {
            it in 'A'..'Z' || it in 'a'..'z'
        }

        val selectedLocale =
            if (hindiCharacters > englishCharacters) {
                Locale("hi", "IN")
            } else {
                Locale("en", "IN")
            }

        val languageResult = tts?.setLanguage(selectedLocale)

        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            tts?.setLanguage(Locale("en", "IN"))
        }

        tts?.speak(
            message,
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId
        )
    }

    override fun onDestroy() {
        try {
            speech?.cancel()
            speech?.destroy()
            speech = null

            if (receiverRegistered) {
                unregisterReceiver(wakeReceiver)
                receiverRegistered = false
            }

            tts?.stop()
            tts?.shutdown()
            tts = null

            handler.removeCallbacksAndMessages(null)
            executor.shutdownNow()

        } catch (_: Exception) {
        }

        // Keep WakeWordService running.
        super.onDestroy()
    }
}
