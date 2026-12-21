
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
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var status: TextView
    private lateinit var output: TextView
    private lateinit var input: EditText
    private lateinit var authPanel: LinearLayout
    private lateinit var chatPanel: LinearLayout
    private lateinit var manualCode: EditText
    private lateinit var authInfo: TextView
    private lateinit var tts: TextToSpeech

    private var speech: SpeechRecognizer? = null
    private var ttsReady = false
    private var receiverRegistered = false
    private var voiceWakeCycle = false
    private var permissionGranted = false
    private var isAuthenticated = false
    private var authStage = "TOKEN"
    private var voiceAttempts = 0
    private var authCode = StringBuilder()
    private var ownerCodeValue = ""

    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        private const val PERMISSION_REQUEST = 101
        private const val WORKER_URL =
            "https://malik-industries-jarvis-4.sm7297875.workers.dev"
    }

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == WakeWordService.ACTION_WAKE_WORD &&
                isAuthenticated
            ) {
                voiceWakeCycle = true
                status.text = "HEY JARVIS DETECTED"

                handler.postDelayed({
                    if (!isFinishing && voiceWakeCycle && isAuthenticated) {
                        startListening()
                    }
                }, 700)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this, this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 30, 24, 24)
            setBackgroundColor(Color.rgb(4, 10, 24))
        }

        fun label(text: String, size: Float, color: Int): TextView {
            return TextView(this).apply {
                this.text = text
                textSize = size
                setTextColor(color)
                setPadding(0, 12, 0, 12)
            }
        }

        root.addView(label("MALIK INDUSTRIES", 17f, Color.LTGRAY))
        root.addView(label("J.A.R.V.I.S. 4.0", 30f, Color.CYAN))

        status = label("SYSTEM INITIALISING...", 14f, Color.GREEN)
        root.addView(status)

        // EXISTING HOLOGRAM
        val hologram = HologramView(this)

        root.addView(
            hologram,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (300 * resources.displayMetrics.density).toInt()
            )
        )

        var hologramRotating = true

        val hologramControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val rotateButton = Button(this).apply {
            text = "PAUSE ROTATION"
        }

        val resetButton = Button(this).apply {
            text = "RESET VIEW"
        }

        hologramControls.addView(
            rotateButton,
            LinearLayout.LayoutParams(0, 55, 1f)
        )

        hologramControls.addView(
            resetButton,
            LinearLayout.LayoutParams(0, 55, 1f)
        )

        root.addView(hologramControls)

        rotateButton.setOnClickListener {
            hologramRotating = !hologramRotating
            hologram.setAutoRotate(hologramRotating)
            rotateButton.text =
                if (hologramRotating) "PAUSE ROTATION"
                else "RESUME ROTATION"
        }

        resetButton.setOnClickListener {
            hologram.resetView()
        }

        // STARTUP AUTHENTICATION PANEL
        authPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        authInfo = label(
            "OWNER AUTHENTICATION REQUIRED",
            17f,
            Color.CYAN
        )
        authPanel.addView(authInfo)

        authPanel.addView(
            label(
                "Speak one character at a time. " +
                    "Use Capital A or Small a for case-sensitive letters. " +
                    "Say Submit when finished.",
                14f,
                Color.WHITE
            )
        )

        manualCode = EditText(this).apply {
            hint = "Manual owner access code"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            visibility = android.view.View.GONE
        }
        authPanel.addView(manualCode)

        val manualSubmit = Button(this).apply {
            text = "VERIFY MANUALLY"
            visibility = android.view.View.GONE
        }
        authPanel.addView(manualSubmit)

        manualSubmit.setOnClickListener {
            val code = manualCode.text.toString()
            if (code.isNotBlank()) {
                verifyAccessCode(code, "manual")
            } else {
                authInfo.text = "PLEASE ENTER YOUR ACCESS CODE"
            }
        }

        root.addView(authPanel)

        // NORMAL CHAT PANEL - LOCKED UNTIL AUTHENTICATED
        chatPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = android.view.View.GONE
        }

        output = label(
            "Good day, Sir. JARVIS is ready.",
            17f,
            Color.WHITE
        )
        chatPanel.addView(output)

        input = EditText(this).apply {
            hint = "Talk to JARVIS..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        chatPanel.addView(input)

        val send = Button(this).apply {
            text = "SEND MESSAGE"
        }
        chatPanel.addView(send)

        val mic = Button(this).apply {
            text = "🎙 ACTIVATE VOICE"
        }
        chatPanel.addView(mic)

        send.setOnClickListener {
            if (!isAuthenticated) return@setOnClickListener

            val message = input.text.toString().trim()
            if (message.isNotEmpty()) {
                askJarvis(message)
            }
        }

        mic.setOnClickListener {
            if (isAuthenticated) {
                voiceWakeCycle = false
                startListening()
            }
        }

        root.addView(chatPanel)

        setContentView(root)

        val filter = IntentFilter(WakeWordService.ACTION_WAKE_WORD)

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

        checkAuthenticationPermissions()
    }

    // PERMISSIONS BEFORE AUTHENTICATION
    private fun checkAuthenticationPermissions() {
        val needed = mutableListOf<String>()

        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (needed.isEmpty()) {
            permissionGranted = true
            if (ttsReady) beginAuthentication()
        } else {
            ActivityCompat.requestPermissions(
                this,
                needed.toTypedArray(),
                PERMISSION_REQUEST
            )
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
            if (ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                permissionGranted = true
                if (ttsReady) beginAuthentication()
            } else {
                status.text = "MICROPHONE PERMISSION DENIED"
                authInfo.text = "MICROPHONE ACCESS IS REQUIRED"
            }
        }
    }

    // STARTUP GREETING
    private fun beginAuthentication() {
        if (isAuthenticated || !permissionGranted || !ttsReady) return

        status.text = "OWNER VERIFICATION REQUIRED"
        authInfo.text = "VOICE ACCESS CODE REQUIRED"

        authStage = "TOKEN"
        authCode.clear()
        speakAuth(
            "Good day, Sir. Please speak your access code. " +
                "Say each character separately. " +
                "Say submit when finished."
        )
    }

    private fun speakAuth(message: String) {
        if (!ttsReady) return

        tts.speak(
            message,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "AUTH_PROMPT"
        )
    }

    // ONE CHARACTER AT A TIME
    private fun startAuthListening() {
        if (isAuthenticated || !permissionGranted) return

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            authInfo.text = "SPEECH RECOGNITION UNAVAILABLE"
            return
        }

        speech?.destroy()
        speech = SpeechRecognizer.createSpeechRecognizer(this)

        speech?.setRecognitionListener(
            object : RecognitionListener {

                override fun onReadyForSpeech(params: Bundle?) {
                    status.text = "LISTENING FOR ACCESS CODE"
                }

                override fun onResults(results: Bundle?) {
                    val words = results?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )?.firstOrNull()

                    speech?.destroy()
                    speech = null

                    if (!words.isNullOrBlank()) {
                        handleAuthSpeech(words)
                    } else {
                        speakAuth("I did not catch that. Please repeat.")
                    }
                }

                override fun onError(error: Int) {
                    speech?.destroy()
                    speech = null
                    if (!isAuthenticated) {
                        speakAuth("Please repeat that character.")
                    }
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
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
                "en-IN"
            )
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
                "en-IN"
            )
            putExtra(
                RecognizerIntent.EXTRA_PARTIAL_RESULTS,
                false
            )
        }

        speech?.startListening(intent)
    }

    private fun handleAuthSpeech(raw: String) {
        val spoken = raw.trim().lowercase(Locale.ROOT)

        if (authStage == "CONFIRM") {
            when {
                spoken.contains("confirm") ||
                    spoken == "yes" ||
                    spoken == "verify" -> {
                    verifyAccessCode(authCode.toString(), "voice")
                }

                spoken.contains("restart") ||
                    spoken.contains("again") ||
                    spoken == "no" -> {
                    authCode.clear()
                    authStage = "TOKEN"
                    speakAuth(
                        "Starting again. Please speak the first character."
                    )
                }

                else -> {
                    speakAuth(
                        "Please say confirm to verify, or restart to start again."
                    )
                }
            }
            return
        }

        if (spoken == "submit" ||
            spoken == "done" ||
            spoken == "finish" ||
            spoken == "finished"
        ) {
            if (authCode.isEmpty()) {
                speakAuth("No characters captured. Please start again.")
                return
            }

            authStage = "CONFIRM"
            authInfo.text =
                "CAPTURED ${authCode.length} CHARACTERS. CODE HIDDEN."

            speakAuth(
                "I have captured ${authCode.length} characters. " +
                    "Your code is hidden. Say confirm to verify, " +
                    "or restart to enter it again."
            )
            return
        }

        val token = normalizeToken(spoken)

        if (token == null) {
            speakAuth(
                "Character unclear. Say one character clearly. " +
                    "For example, capital A, small a, or at."
            )
            return
        }

        authCode.append(token)

        authInfo.text =
            "CAPTURED ${authCode.length} CHARACTERS. CODE HIDDEN."

        speakAuth(
            "Captured. Speak the next character, " +
                "or say submit when finished."
        )
    }

    // TOKEN CONVERSION
    private fun normalizeToken(value: String): String? {
        val s = value.trim().lowercase(Locale.ROOT)
            .replace(Regex("[.,!?]"), "")
            .replace(Regex("\\s+"), " ")

        val symbols = mapOf(
            "at" to "@",
            "at sign" to "@",
            "hash" to "#",
            "hashtag" to "#",
            "pound" to "#",
            "dollar" to "$",
            "dollar sign" to "$",
            "underscore" to "_",
            "under score" to "_",
            "hyphen" to "-",
            "dash" to "-",
            "minus" to "-",
            "dot" to ".",
            "period" to ".",
            "full stop" to ".",
            "plus" to "+",
            "plus sign" to "+",
            "star" to "*",
            "asterisk" to "*",
            "exclamation" to "!",
            "exclamation mark" to "!",
            "question mark" to "?",
            "percent" to "%",
            "ampersand" to "&",
            "and sign" to "&"
        )

        symbols[s]?.let { return it }

        val digits = mapOf(
            "zero" to "0",
            "oh" to "0",
            "one" to "1",
            "two" to "2",
            "three" to "3",
            "four" to "4",
            "five" to "5",
            "six" to "6",
            "seven" to "7",
            "eight" to "8",
            "nine" to "9"
        )

        digits[s]?.let { return it }

        val capital = Regex("^(capital|uppercase) ([a-z])$")
            .matchEntire(s)

        if (capital != null) {
            return capital.groupValues[2].uppercase(Locale.ROOT)
        }

        val small = Regex("^(small|lowercase) ([a-z])$")
            .matchEntire(s)

        if (small != null) {
            return small.groupValues[2]
        }

        if (s.length == 1 && s[0].isLetterOrDigit()) {
            return s
        }

        return null
    }

        // SERVER-SIDE VERIFICATION
    private fun verifyAccessCode(code: String, mode: String) {
        if (code.isBlank() || authStage == "VERIFYING") return

        authStage = "VERIFYING"
        status.text = "VERIFYING OWNER ACCESS..."
        authInfo.text = "SECURE VERIFICATION IN PROGRESS"

        speech?.destroy()
        speech = null

        executor.execute {
            var responseCode = 0
            var response = ""

            try {
                val connection = URL(
                    "$WORKER_URL/api/verify"
                ).openConnection() as HttpURLConnection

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
                    .put("mode", mode)
                    .toString()

                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }

                responseCode = connection.responseCode

                val stream =
                    if (responseCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }

                response = stream?.bufferedReader()
                    ?.use { it.readText() } ?: ""

                connection.disconnect()

                val json = JSONObject(response)
                val verified =
                    responseCode in 200..299 &&
                    json.optBoolean("ok", false)

                val fallback =
                    json.optBoolean("voiceFallback", false)

                runOnUiThread {
                    if (verified) {
                        ownerCodeValue = code
                        isAuthenticated = true
                        authStage = "AUTHENTICATED"

                        authPanel.visibility =
                            android.view.View.GONE
                        chatPanel.visibility =
                            android.view.View.VISIBLE

                        status.text = "ACCESS GRANTED"
                        output.text =
                            "Good day, Sir. All systems are ready."

                        speak(
                            "Access granted. Good day, Sir. " +
                                "JARVIS is now online."
                        )

                        startWakeService()

                    } else {
                        if (mode == "voice") {
                            voiceAttempts++
                            authCode.clear()
                            authStage = "TOKEN"

                            if (fallback || voiceAttempts >= 3) {
                                showManualFallback()
                            } else {
                                status.text = "ACCESS DENIED"
                                authInfo.text =
                                    "VOICE ATTEMPT $voiceAttempts OF 3 FAILED"

                                speakAuth(
                                    "Access denied, Sir. " +
                                        "Please try again. " +
                                        "Speak the next character."
                                )
                            }

                        } else {
                            authStage = "MANUAL"

                            status.text = "ACCESS DENIED"

                            if (responseCode == 429) {
                                authInfo.text =
                                    "TOO MANY ATTEMPTS. TRY AFTER 15 MINUTES."

                                speak(
                                    "Access denied, Sir. " +
                                        "Too many attempts. " +
                                        "Please try again after fifteen minutes."
                                )
                            } else {
                                authInfo.text =
                                    "ACCESS DENIED. PLEASE TRY AGAIN."

                                manualCode.text.clear()

                                speak(
                                    "Access denied, Sir. " +
                                        "Please enter your access code again."
                                )
                            }
                        }
                    }
                }

            } catch (e: Exception) {
                runOnUiThread {
                    authStage = if (mode == "voice") "TOKEN" else "MANUAL"
                    status.text = "VERIFICATION CONNECTION ERROR"
                    authInfo.text =
                        "SERVER CONNECTION FAILED. PLEASE RETRY."

                    if (mode == "voice") {
                        speakAuth(
                            "Connection error. " +
                                "Please repeat your access code."
                        )
                    } else {
                        speak(
                            "Connection error, Sir. " +
                                "Please try again."
                        )
                    }
                }
            }
        }
    }

    // MANUAL FALLBACK AFTER THREE VOICE FAILURES
    private fun showManualFallback() {
        authStage = "MANUAL"

        authInfo.text =
            "VOICE VERIFICATION FAILED. ENTER CODE MANUALLY."

        manualCode.visibility = android.view.View.VISIBLE

        if (authPanel.childCount > 3) {
            authPanel.getChildAt(3).visibility =
                android.view.View.VISIBLE
        }

        status.text = "MANUAL AUTHENTICATION REQUIRED"

        speak(
            "Voice authentication failed, Sir. " +
                "Please enter your access code manually."
        )

        manualCode.requestFocus()
    }

    // TEXT AND VOICE CHAT
    private fun askJarvis(message: String) {
        if (!isAuthenticated || message.isBlank()) return

        input.text.clear()
        status.text = "JARVIS THINKING..."

        executor.execute {
            try {
                val connection = URL(
                    "$WORKER_URL/api/chat"
                ).openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.connectTimeout = 15000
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

                val stream =
                    if (responseCode in 200..299) {
                        connection.inputStream
                    } else {
                        connection.errorStream
                    }

                val response = stream?.bufferedReader()
                    ?.use { it.readText() } ?: ""

                connection.disconnect()

                val json = JSONObject(response)

                if (responseCode !in 200..299) {
                    throw Exception(
                        json.optString("error", "AI request failed")
                    )
                }

                val reply = json.optString("reply", "")

                if (reply.isBlank()) {
                    throw Exception("Empty AI response")
                }

                runOnUiThread {
                    output.text = reply
                    status.text = "JARVIS ONLINE"
                    speak(reply)
                }

            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "CONNECTION ERROR"
                    output.text = "Sir, ${e.message ?: "Something went wrong."}"
                    speak("Sorry Sir. I am unable to connect right now.")
                }
            }
        }
    }

    // NORMAL VOICE INPUT
    private fun startListening() {
        if (!isAuthenticated) return

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "SPEECH RECOGNITION UNAVAILABLE"
            finishVoiceCycle()
            return
        }

        speech?.destroy()
        speech = SpeechRecognizer.createSpeechRecognizer(this)

        speech?.setRecognitionListener(
            object : RecognitionListener {

                override fun onReadyForSpeech(params: Bundle?) {
                    status.text = "LISTENING..."
                }

                override fun onResults(results: Bundle?) {
                    val message = results?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )?.firstOrNull()

                    speech?.destroy()
                    speech = null

                    if (!message.isNullOrBlank()) {
                        askJarvis(message)
                    } else {
                        status.text = "NO VOICE DETECTED"
                        finishVoiceCycle()
                    }
                }

                override fun onError(error: Int) {
                    speech?.destroy()
                    speech = null

                    status.text = "VOICE INPUT ERROR"
                    finishVoiceCycle()
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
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
                RecognizerIntent.EXTRA_PARTIAL_RESULTS,
                false
            )
        }

        speech?.startListening(intent)
    }

    // TEXT TO SPEECH
    private fun speak(message: String) {
        if (!ttsReady) return

        tts.speak(
            message,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "JARVIS_REPLY"
        )
    }

    // TTS INITIALISATION AND AUTH PROMPT LISTENER
    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            val languageResult = tts.setLanguage(Locale("en", "IN"))

            ttsReady =
                languageResult != TextToSpeech.LANG_MISSING_DATA &&
                languageResult != TextToSpeech.LANG_NOT_SUPPORTED

            tts.setSpeechRate(0.95f)
            tts.setPitch(0.95f)

            tts.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {

                    override fun onStart(utteranceId: String?) {}

                    override fun onDone(utteranceId: String?) {
                        handler.post {
                            when (utteranceId) {
                                "AUTH_PROMPT" -> {
                                    if (!isAuthenticated &&
                                        permissionGranted &&
                                        authStage != "VERIFYING"
                                    ) {
                                        startAuthListening()
                                    }
                                }

                                "JARVIS_REPLY" -> {
                                    finishVoiceCycle()
                                }
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        handler.post {
                            if (utteranceId == "AUTH_PROMPT" &&
                                !isAuthenticated
                            ) {
                                startAuthListening()
                            } else {
                                finishVoiceCycle()
                            }
                        }
                    }
                }
            )

            if (permissionGranted) {
                beginAuthentication()
            }

        } else {
            ttsReady = false
            status.text = "VOICE ENGINE INITIALISATION FAILED"
            authInfo.text = "PLEASE CHECK ANDROID TEXT TO SPEECH"
        }
    }

    // WAKE WORD SERVICE
    private fun startWakeService() {
        if (!isAuthenticated) return

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            status.text = "MICROPHONE PERMISSION REQUIRED"
            return
        }

        val serviceIntent = Intent(
            this,
            WakeWordService::class.java
        )

        try {
            ContextCompat.startForegroundService(
                this,
                serviceIntent
            )
        } catch (e: Exception) {
            status.text = "WAKE SERVICE START FAILED"
        }
    }

    private fun rearmWakeService() {
        if (!isAuthenticated) return

        val serviceIntent = Intent(
            this,
            WakeWordService::class.java
        ).apply {
            action = WakeWordService.ACTION_REARM
        }

        try {
            ContextCompat.startForegroundService(
                this,
                serviceIntent
            )
        } catch (_: Exception) {
            status.text = "WAKE SERVICE RESTART FAILED"
        }
    }

    private fun finishVoiceCycle() {
        if (!voiceWakeCycle || !isAuthenticated) return

        voiceWakeCycle = false

        speech?.destroy()
        speech = null

        handler.postDelayed({
            if (!isFinishing && isAuthenticated) {
                rearmWakeService()
            }
        }, 900)
    }

    override fun onDestroy() {
        speech?.destroy()
        speech = null

        if (receiverRegistered) {
            try {
                unregisterReceiver(wakeReceiver)
            } catch (_: Exception) {
            }
        }

        if (::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }

        executor.shutdownNow()
        handler.removeCallbacksAndMessages(null)

        super.onDestroy()
    }
}
    
