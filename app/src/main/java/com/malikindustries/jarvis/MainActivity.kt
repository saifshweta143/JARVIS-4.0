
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
import android.text.InputType
import android.view.View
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
    private lateinit var verifyButton: Button
    private lateinit var tts: TextToSpeech

    private var speech: SpeechRecognizer? = null
    private var ttsReady = false
    private var receiverRegistered = false
    private var voiceWakeCycle = false
    private var permissionGranted = false
    private var isAuthenticated = false
    private var wakeServiceStarted = false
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
            if (
                intent?.action == WakeWordService.ACTION_WAKE_WORD &&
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

        // MANUAL-ONLY OWNER AUTHENTICATION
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
                "Enter your owner access code to activate JARVIS.",
                14f,
                Color.WHITE
            )
        )

        manualCode = EditText(this).apply {
            hint = "Enter owner access code"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }

        authPanel.addView(manualCode)

        verifyButton = Button(this).apply {
            text = "VERIFY ACCESS CODE"
        }

        authPanel.addView(verifyButton)

        verifyButton.setOnClickListener {
            val code = manualCode.text.toString()

            if (code.isNotBlank()) {
                verifyAccessCode(code)
            } else {
                authInfo.text = "PLEASE ENTER YOUR ACCESS CODE"
            }
        }

        root.addView(authPanel)

        // CHAT PANEL
        chatPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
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
            text = "ACTIVATE VOICE"
        }
        chatPanel.addView(mic)

        send.setOnClickListener {
            if (!isAuthenticated) return@setOnClickListener

            val message = input.text.toString().trim()

            if (message.isNotEmpty()) {
                input.setText("")
                askJarvis(message)
            }
        }

        mic.setOnClickListener {
            if (isAuthenticated) {
                voiceWakeCycle = wakeServiceStarted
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

    // PERMISSIONS
    private fun checkAuthenticationPermissions() {
        val needed = mutableListOf<String>()

        if (
            ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }

        if (
            Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (needed.isEmpty()) {
            permissionGranted = true
            status.text = "OWNER LOGIN REQUIRED"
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
            permissionGranted =
                ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

            status.text =
                if (permissionGranted) "OWNER LOGIN REQUIRED"
                else "MICROPHONE PERMISSION DENIED"

            authInfo.text =
                if (permissionGranted) "ENTER OWNER ACCESS CODE"
                else "ALLOW MICROPHONE ACCESS FOR HEY JARVIS"
        }
    }

    // SERVER-SIDE MANUAL VERIFICATION
    private fun verifyAccessCode(code: String) {
        if (code.isBlank() || isAuthenticated) return

        verifyButton.isEnabled = false
        manualCode.isEnabled = false

        status.text = "VERIFYING OWNER ACCESS..."
        authInfo.text = "SECURE VERIFICATION IN PROGRESS"

        executor.execute {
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
                    .put("mode", "manual")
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
                val verified =
                    responseCode in 200..299 &&
                    json.optBoolean("ok", false)

                runOnUiThread {
                    if (verified) {
                        ownerCodeValue = code
                        isAuthenticated = true

                        authPanel.visibility = View.GONE
                        chatPanel.visibility = View.VISIBLE

                        manualCode.text.clear()

                        status.text = "ACCESS GRANTED"
                        output.text =
                            "Good day, Sir. All systems are ready."

                        speak(
                            "Access granted. Good day, Sir. " +
                                "JARVIS is now online.",
                            "AUTH_SUCCESS"
                        )
                    } else {
                        verifyButton.isEnabled = true
                        manualCode.isEnabled = true
                        manualCode.text.clear()

                        status.text = "ACCESS DENIED"

                        authInfo.text =
                            if (responseCode == 429) {
                                "TOO MANY ATTEMPTS. PLEASE WAIT."
                            } else {
                                "INVALID ACCESS CODE. PLEASE TRY AGAIN."
                            }

                        speak(
                            if (responseCode == 429) {
                                "Too many attempts, Sir. Please wait before trying again."
                            } else {
                                "Access denied, Sir. Please try again."
                            }
                        )
                    }
                }

            } catch (e: Exception) {
                runOnUiThread {
                    verifyButton.isEnabled = true
                    manualCode.isEnabled = true

                    status.text = "CONNECTION ERROR"
                    authInfo.text =
                        "SERVER CONNECTION FAILED. PLEASE RETRY."
                }
            }
        }
    }

    // WAKE WORD SERVICE
    private fun startWakeService() {
        if (!isAuthenticated) return

        if (!permissionGranted) {
            status.text = "MICROPHONE PERMISSION REQUIRED"
            return
        }

        try {
            val intent = Intent(this, WakeWordService::class.java)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, intent)
            } else {
                startService(intent)
            }

            wakeServiceStarted = true
            status.text = "JARVIS ONLINE • LISTENING FOR HEY JARVIS"

        } catch (e: Exception) {
            status.text = "WAKE SERVICE ERROR: ${e.message}"
        }
    }

    private fun rearmWakeService() {
        if (!isAuthenticated || !wakeServiceStarted) return

        try {
            val intent = Intent(this, WakeWordService::class.java).apply {
                action = WakeWordService.ACTION_REARM
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, intent)
            } else {
                startService(intent)
            }
        } catch (_: Exception) {
            status.text = "WAKE SERVICE RESTART FAILED"
        }
    }

    // NORMAL VOICE COMMANDS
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
                        status.text = "LISTENING FOR COMMAND"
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
                            output.text = "I did not catch that, Sir."
                            finishVoiceCycle()
                        }
                    }

                    override fun onError(error: Int) {
                        speech?.destroy()
                        speech = null

                        status.text = "VOICE INPUT ENDED"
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
                    RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
                    "hi-IN"
                )
                putExtra(
                    RecognizerIntent.EXTRA_PARTIAL_RESULTS,
                    false
                )
            }

            speech?.startListening(intent)

        } catch (e: Exception) {
            status.text = "VOICE ERROR"
            finishVoiceCycle()
        }
    }

    // GEMINI / CLOUDFLARE CONNECTION
    private fun askJarvis(message: String) {
        if (!isAuthenticated) return

        status.text = "JARVIS PROCESSING..."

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
                        json.optString("error", "Server error")
                    )
                }

                val reply = json.optString(
                    "reply",
                    "I could not generate a response, Sir."
                )

                runOnUiThread {
                    output.text = reply
                    status.text = "JARVIS ONLINE"
                    speak(reply)
                }

            } catch (e: Exception) {
                runOnUiThread {
                    output.text =
                        "Connection error: ${e.message}"
                    status.text = "SYSTEM CONNECTION ERROR"
                    finishVoiceCycle()
                }
            }
        }
    }

    // TEXT TO SPEECH
    private fun speak(
        message: String,
        utteranceId: String = "JARVIS_REPLY"
    ) {
        if (!ttsReady) {
   
