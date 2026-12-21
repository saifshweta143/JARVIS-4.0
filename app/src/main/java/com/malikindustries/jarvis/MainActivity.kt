package com.malikindustries.jarvis

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.*
import android.graphics.Color
import android.text.InputType
import androidx.core.app.ActivityCompat
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {

    private lateinit var status: TextView
    private lateinit var output: TextView
    private lateinit var input: EditText
    private lateinit var ownerCode: EditText
    private lateinit var workerUrl: EditText
    private lateinit var tts: TextToSpeech

    private var speech: SpeechRecognizer? = null
    private val executor = Executors.newSingleThreadExecutor()

    companion object {
        private const val PERMISSION_REQUEST = 101
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 23) {
    val permissions = arrayOf(
        android.Manifest.permission.RECORD_AUDIO
    )
    if (checkSelfPermission(permissions[0]) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
        requestPermissions(permissions, 4001)
    }
        }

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

        workerUrl = EditText(this).apply {
            hint = "Cloudflare Worker URL"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        root.addView(workerUrl)

        ownerCode = EditText(this).apply {
            hint = "Owner access code"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        root.addView(ownerCode)

        output = label(
            "Good day, Sir. JARVIS is ready.",
            17f,
            Color.WHITE
        )
        root.addView(output)

        input = EditText(this).apply {
            hint = "Talk to JARVIS..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        root.addView(input)

        val send = Button(this).apply {
            text = "SEND MESSAGE"
        }
        root.addView(send)

        val mic = Button(this).apply {
            text = "🎙 ACTIVATE VOICE"
        }
        root.addView(mic)

        send.setOnClickListener {
            val message = input.text.toString().trim()
            if (message.isNotEmpty()) {
                askJarvis(message)
            }
        }

        mic.setOnClickListener {
            startListening()
        }

        setContentView(root)
        if (
    checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
    android.content.pm.PackageManager.PERMISSION_GRANTED
) {
    androidx.core.content.ContextCompat.startForegroundService(
        this,
        android.content.Intent(this, WakeWordService::class.java)
    )
        }

        status.text = "SYSTEM ONLINE • CHECKING PERMISSIONS"

        checkWakePermissions()
    }

    private fun checkWakePermissions() {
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
            startWakeService()
        } else {
            ActivityCompat.requestPermissions(
                this,
                needed.toTypedArray(),
                PERMISSION_REQUEST
            )
        }
    }

    private fun startWakeService() {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            status.text = "MICROPHONE PERMISSION REQUIRED"
            return
        }

        try {
            val serviceIntent = Intent(
                this,
                WakeWordService::class.java
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }

            status.text = "JARVIS VOICE SERVICE ACTIVE"

        } catch (e: Exception) {
            status.text = "SERVICE ERROR: ${e.message}"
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
                startWakeService()
            } else {
                status.text = "MICROPHONE PERMISSION DENIED"
            }
        }
    }

    private fun askJarvis(message: String) {
        val endpoint = workerUrl.text.toString()
            .trim()
            .trimEnd('/')

        val code = ownerCode.text.toString()

        if (!endpoint.startsWith("https://") || code.isBlank()) {
            output.text = "Please enter your Worker URL and owner code."
            return
        }

        status.text = "CONNECTING TO AI BRAIN..."

        executor.execute {
            try {
                val connection = URL("$endpoint/api/chat")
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
                    code
                )

                val body = JSONObject()
                    .put("message", message)
                    .toString()

                connection.outputStream.use {
                    it.write(body.toByteArray(Charsets.UTF_8))
                }

                val stream =
                    if (connection.responseCode in 200..299)
                        connection.inputStream
                    else
                        connection.errorStream

                val response = stream.bufferedReader()
                    .use { it.readText() }

                val json = JSONObject(response)

                val reply = json.optString(
                    "reply",
                    json.optString("response", "")
                )

                runOnUiThread {
                    if (reply.isNotBlank()) {
                        output.text = reply
                        speak(reply)
                        status.text = "JARVIS ONLINE"
                    } else {
                        output.text = "AI response: $response"
                        status.text = "RESPONSE RECEIVED"
                    }
                }

                connection.disconnect()

            } catch (e: Exception) {
                runOnUiThread {
                    output.text = "Connection error: ${e.message}"
                    status.text = "CONNECTION FAILED"
                }
            }
        }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            output.text = "Speech recognition is unavailable."
            return
        }

        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            checkWakePermissions()
            return
        }

        speech?.destroy()

        speech = SpeechRecognizer.createSpeechRecognizer(this)

        speech?.setRecognitionListener(
            object : android.speech.RecognitionListener {

                override fun onReadyForSpeech(params: Bundle?) {
                    status.text = "LISTENING..."
                }

                override fun onResults(results: Bundle?) {
                    val words = results?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )?.firstOrNull()

                    if (!words.isNullOrBlank()) {
                        input.setText(words)
                        askJarvis(words)
                    }
                }

                override fun onError(error: Int) {
                    status.text = "VOICE INPUT ERROR: $error"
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
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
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
    }

    private fun speak(message: String) {
        val clean = message.replace(Regex("[*_#`]"), "")

        tts.speak(
            clean,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "JARVIS_REPLY"
        )
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            tts.language = Locale("en", "IN")
            tts.setSpeechRate(0.92f)
        }
    }

    override fun onDestroy() {
        speech?.destroy()
        tts.stop()
        tts.shutdown()
        executor.shutdown()
        super.onDestroy()
    }
}
