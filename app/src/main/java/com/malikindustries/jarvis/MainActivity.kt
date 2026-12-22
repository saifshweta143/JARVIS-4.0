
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

    companion object {
        private const val PERMISSION_REQUEST = 101

        private const val WORKER_URL =
            "https://malik-industries-jarvis-4.sm7297875.workers.dev"
    }

    private val wakeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!isAuthenticated) return

            voiceWakeCycle = true

            status.text = "JARVIS ACTIVATED"
            startListening()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(3, 10, 18)
        window.navigationBarColor = Color.rgb(3, 10, 18)

        tts = TextToSpeech(this, this)

        buildInterface()
        registerWakeReceiver()
        checkAuthenticationPermissions()
    }

    private fun buildInterface() {
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.rgb(3, 10, 18))

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(18, 20, 18, 24)
        root.gravity = Gravity.CENTER_HORIZONTAL

        scroll.addView(root)

        val heading = TextView(this)
        heading.text = "MALIK INDUSTRIES"
        heading.textSize = 23f
        heading.setTextColor(Color.CYAN)
        heading.gravity = Gravity.CENTER
        root.addView(heading)

        val subtitle = TextView(this)
        subtitle.text = "J.A.R.V.I.S. 4.0"
        subtitle.textSize = 17f
        subtitle.setTextColor(Color.WHITE)
        subtitle.gravity = Gravity.CENTER
        root.addView(subtitle)

        status = TextView(this)
        status.text = "SYSTEM INITIALIZING..."
        status.textSize = 13f
        status.setTextColor(Color.CYAN)
        status.gravity = Gravity.CENTER
        status.setPadding(0, 16, 0, 12)
        root.addView(status)

        hologram = HologramView(this)
        root.addView(
            hologram,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                300
            )
        )

        val hologramControls = LinearLayout(this)
        hologramControls.gravity = Gravity.CENTER
        hologramControls.orientation = LinearLayout.HORIZONTAL

        val rotateButton = Button(this)
        rotateButton.text = "PAUSE / RESUME"
        rotateButton.setOnClickListener {
            hologramRotating = !hologramRotating
            hologram.setAutoRotate(hologramRotating)
        }

        val resetButton = Button(this)
        resetButton.text = "RESET VIEW"
        resetButton.setOnClickListener {
            hologram.resetView()
        }

        hologramControls.addView(rotateButton)
        hologramControls.addView(resetButton)
        root.addView(hologramControls)

        // MANUAL OWNER AUTHENTICATION

        authPanel = LinearLayout(this)
        authPanel.orientation = LinearLayout.VERTICAL
        authPanel.setPadding(0, 22, 0, 12)

        val authTitle = TextView(this)
        authTitle.text = "OWNER AUTHENTICATION"
        authTitle.textSize = 18f
        authTitle.setTextColor(Color.CYAN)
        authTitle.gravity = Gravity.CENTER
        authPanel.addView(authTitle)

        authInfo = TextView(this)
        authInfo.text = "Enter your owner access code."
        authInfo.textSize = 14f
        authInfo.setTextColor(Color.WHITE)
        authInfo.gravity = Gravity.CENTER
        authInfo.setPadding(0, 12, 0, 12)
        authPanel.addView(authInfo)

        manualCode = EditText(this)
        manualCode.hint = "Enter owner access code"
        manualCode.setHintTextColor(Color.GRAY)
        manualCode.setTextColor(Color.WHITE)
        manualCode.inputType =
            InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_PASSWORD
        manualCode.setSingleLine(true)
        authPanel.addView(
            manualCode,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        verifyButton = Button(this)
        verifyButton.text = "VERIFY ACCESS"
        verifyButton.setOnClickListener {
            verifyAccessCode(manualCode.text.toString())
        }
        authPanel.addView(verifyButton)

        root.addView(authPanel)

        // CHAT INTERFACE

        chatPanel = LinearLayout(this)
        chatPanel.orientation = LinearLayout.VERTICAL
        chatPanel.setPadding(0, 20, 0, 12)
        chatPanel.visibility = View.GONE

        val chatTitle = TextView(this)
        chatTitle.text = "JARVIS COMMUNICATION"
        chatTitle.textSize = 17f
        chatTitle.setTextColor(Color.CYAN)
        chatTitle.gravity = Gravity.CENTER
        chatPanel.addView(chatTitle)

        output = TextView(this)
        output.text = "Good day, Sir. JARVIS is ready."
        output.textSize = 15f
        output.setTextColor(Color.WHITE)
        output.setPadding(12, 16, 12, 16)
        output.minHeight = 120
        chatPanel.addView(
            output,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        input = EditText(this)
        input.hint = "Type your command..."
        input.setHintTextColor(Color.GRAY)
        input.setTextColor(Color.WHITE)
        chatPanel.addView(input)

        val chatButtons = LinearLayout(this)
        chatButtons.gravity = Gravity.CENTER

        val sendButton = Button(this)
        sendButton.text = "SEND"
        sendButton.setOnClickListener {
            val message = input.text.toString().trim()
            if (message.isNotEmpty()) {
                input.text.clear()
                askJarvis(message)
            }
        }

        val micButton = Button(this)
        micButton.text = "VOICE"
        micButton.setOnClickListener {
            if (isAuthenticated && permissionGranted) {
                voiceWakeCycle = wakeServiceStarted
                startListening()
            } else {
                status.text = "MICROPHONE PERMISSION REQUIRED"
            }
        }

        chatButtons.addView(sendButton)
        chatButtons.addView(micButton)
        chatPanel.addView(chatButtons)

        root.addView(chatPanel)

        setContentView(scroll)
    }

    private fun checkAuthenticationPermissions() {
        val permissions = mutableListOf<String>()

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissions.add(Manifest.permission.RECORD_AUDIO)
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
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (permissions.isNotEmpty()) {
            requestPermissions(
                permissions.toTypedArray(),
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

    // MANUAL-ONLY AUTHENTICATION

    private fun verifyAccessCode(code: String) {
        if (code.isBlank() || isAuthenticated) return

        verifyButton.isEnabled = false
        manualCode.isEnabled = false
        authInfo.text = "Verifying owner access..."
        status.text = "AUTHENTICATING..."

        executor.execute {
            var connection: HttpURLConnection? = null

            try {
                val url = URL("$WORKER_URL/api/verify")
                connection = url.openConnection() as HttpURLConnection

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

                        val message =
                            if (responseCode == 429) {
                                "Too many attempts. Please wait before trying again."
                            } else {
                                "Access denied, Sir. Please try again."
                            }

                        authInfo.text = message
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
                        "Connection error. Check your internet and try again."

                    status.text = "CONNECTION ERROR"
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    // WAKE WORD SERVICE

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
            val intent = Intent(
                this,
                WakeWordService::class.java
            )

            ContextCompat.startForegroundService(this, intent)

            wakeServiceStarted = true
            status.text = "JARVIS ONLINE • SAY HEY JARVIS"

        } catch (e: Exception) {
            status.text = "WAKE SERVICE ERROR: ${e.message}"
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

            ContextCompat.startForegroundService(this, intent)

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
                        runOnUiThread {
                            status.text = "LISTENING..."
                        }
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
            }

            speech?.startListening(intent)

        } catch (e: Exception) {
            status.text = "VOICE START ERROR: ${e.message}"
            finishVoiceCycle()
        }
    }

    // GEMINI AI THROUGH CLOUDFLARE WORKER

    private fun askJarvis(message: String) {
        if (!isAuthenticated || ownerCodeValue.isBlank()) return

        status.text = "JARVIS THINKING..."
        output.text = "Processing: $message"

        executor.execute {
            var connection: HttpURLConnection? = null

            try {
                val url = URL("$WORKER_URL/api/chat")
                connection = url.openConnection() as HttpURLConnection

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
                    connection.inputS
