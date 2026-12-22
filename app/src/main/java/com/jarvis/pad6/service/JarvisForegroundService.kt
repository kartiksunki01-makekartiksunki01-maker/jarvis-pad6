package com.jarvis.pad6.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jarvis.pad6.JarvisApp
import com.jarvis.pad6.MainActivity
import com.jarvis.pad6.R
import com.jarvis.pad6.ai.PortalAuthLauncher
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.VoiceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

class JarvisForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListeningLoopActive = false
    private var retryDelayMs = 900L

    private var windowManager: WindowManager? = null
    private var floatingRoot: View? = null
    private var isOverlayExpanded = false
    private var overlayParams: WindowManager.LayoutParams? = null
    private var activeAiChipView: TextView? = null
    private var orbStatusView: TextView? = null

    private val container get() = (applicationContext as JarvisApp).container

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startForegroundSafely()
        container.setServiceRunning(true)
        container.database.addLog("SERVICE", "Always-on foreground service started.")

        scope.launch {
            container.activeProvider.collectLatest { provider ->
                activeAiChipView?.text = "AI: ${provider.shortName} ▾"
                updateNotification()
            }
        }
        scope.launch {
            container.voiceState.collectLatest { state ->
                orbStatusView?.text = when (state) {
                    VoiceState.LISTENING -> "●"
                    VoiceState.THINKING -> "◌"
                    VoiceState.SPEAKING -> "◉"
                    else -> "J"
                }
                if (state == VoiceState.SPEAKING && isListeningLoopActive) {
                    // Pause recognizer while TTS speaks to prevent echo feedback loop
                    stopRecognizerInstance()
                } else if (state == VoiceState.IDLE && isListeningLoopActive && container.settings.continuousVoiceEnabled) {
                    scheduleNextListen(700L)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundSafely()
        when (intent?.action) {
            ACTION_STOP -> {
                container.setAlwaysOnEnabled(false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_LISTEN_ONCE -> {
                startSingleListen()
            }
            ACTION_TOGGLE_CONTINUOUS -> {
                val next = !container.settings.continuousVoiceEnabled
                container.setContinuousVoice(next)
                if (next) startContinuousVoice() else stopContinuousVoice()
            }
            ACTION_SHOW_HUD -> {
                showFloatingOverlay()
            }
            ACTION_HIDE_HUD -> {
                removeFloatingOverlay()
            }
            ACTION_START, null -> {
                if (container.settings.floatingHudEnabled) showFloatingOverlay()
                if (container.settings.continuousVoiceEnabled) startContinuousVoice()
            }
        }
        updateNotification()
        return START_STICKY
    }

    private fun startForegroundSafely() {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val notif = buildNotification()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (hasMic) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
        } else 0

        runCatching {
            ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
        }.onFailure {
            runCatching {
                val fallbackType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else 0
                ServiceCompat.startForeground(this, NOTIF_ID, notif, fallbackType)
            }
        }
    }

    // ---- Speech Recognition Loop ----

    private fun startContinuousVoice() {
        if (!hasMicPermission() || !SpeechRecognizer.isRecognitionAvailable(this)) {
            container.updateVoiceState(VoiceState.ERROR)
            return
        }
        isListeningLoopActive = true
        retryDelayMs = 900L
        container.database.addLog("VOICE", "Hands-free wake listening enabled (\"${container.settings.wakePhrase}\").")
        scheduleNextListen(250L)
    }

    private fun stopContinuousVoice() {
        isListeningLoopActive = false
        mainHandler.removeCallbacksAndMessages(null)
        stopRecognizerInstance()
        container.updateVoiceState(VoiceState.IDLE)
    }

    private fun startSingleListen() {
        if (!hasMicPermission() || !SpeechRecognizer.isRecognitionAvailable(this)) {
            container.updateVoiceState(VoiceState.ERROR)
            return
        }
        container.stopSpeaking()
        mainHandler.post { launchRecognizer(requireWakePhrase = false) }
    }

    private fun scheduleNextListen(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        if (isListeningLoopActive && container.voiceState.value != VoiceState.SPEAKING) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private val restartRunnable = Runnable {
        if (isListeningLoopActive && container.voiceState.value != VoiceState.SPEAKING) {
            launchRecognizer(requireWakePhrase = true)
        }
    }

    private fun launchRecognizer(requireWakePhrase: Boolean) {
        stopRecognizerInstance()
        runCatching {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        container.updateVoiceState(VoiceState.LISTENING)
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onError(error: Int) {
                        if (isListeningLoopActive) {
                            // Exponential-ish backoff to stay cool and preserve Pad 6 battery
                            retryDelayMs = when (error) {
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                                SpeechRecognizer.ERROR_CLIENT -> (retryDelayMs * 2).coerceAtMost(8000L)
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                    isListeningLoopActive = false
                                    container.updateVoiceState(VoiceState.ERROR)
                                    return
                                }
                                else -> 1200L
                            }
                            scheduleNextListen(retryDelayMs)
                        } else {
                            container.updateVoiceState(VoiceState.IDLE)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        retryDelayMs = 900L
                        val transcript = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()

                        if (transcript.isNotBlank()) {
                            handleSpokenTranscript(transcript, requireWakePhrase)
                        } else if (isListeningLoopActive) {
                            scheduleNextListen(900L)
                        } else {
                            container.updateVoiceState(VoiceState.IDLE)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            speechRecognizer?.startListening(intent)
        }.onFailure {
            container.updateVoiceState(VoiceState.ERROR)
        }
    }

    private fun handleSpokenTranscript(transcript: String, requireWakePhrase: Boolean) {
        val wake = container.settings.wakePhrase.lowercase()
        val lower = transcript.lowercase()
        if (requireWakePhrase) {
            if (!lower.contains(wake) && !lower.contains("jarvis")) {
                scheduleNextListen(800L)
                return
            }
            val cleaned = lower
                .replace(wake, "")
                .replace("jarvis", "")
                .trim(' ', ',', '.', ':')
            if (cleaned.isBlank()) {
                container.speak("Yes? Listening.")
                scheduleNextListen(1400L)
                return
            }
            container.processUserInput(cleaned, fromVoice = true)
        } else {
            container.processUserInput(transcript, fromVoice = true)
        }
    }

    private fun stopRecognizerInstance() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    // ---- Floating Arc-Reactor HUD Overlay ----

    private fun showFloatingOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            container.database.addLog("HUD", "Overlay permission needed to display floating JARVIS bubble.")
            return
        }
        if (floatingRoot != null) return

        val density = resources.displayMetrics.density
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = (220 * density).toInt()
        }
        overlayParams = params
        isOverlayExpanded = false
        val bubble = buildCollapsedBubble()
        floatingRoot = bubble
        runCatching { windowManager?.addView(bubble, params) }
    }

    private fun removeFloatingOverlay() {
        floatingRoot?.let { runCatching { windowManager?.removeView(it) } }
        floatingRoot = null
        activeAiChipView = null
        orbStatusView = null
        isOverlayExpanded = false
    }

    private fun buildCollapsedBubble(): View {
        val density = resources.displayMetrics.density
        val size = (58 * density).toInt()
        val orb = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(size, size)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E60A1320"))
                setStroke((2.5f * density).toInt(), Color.parseColor("#00E5FF"))
            }
            elevation = 14f * density
        }
        val label = TextView(this).apply {
            text = "J"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        orbStatusView = label
        orb.addView(label)

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragging = false
        orb.setOnTouchListener { _, ev ->
            val p = overlayParams ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    startX = p.x
                    startY = p.y
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (ev.rawX - downX).toInt()
                    val dy = (ev.rawY - downY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) dragging = true
                    p.x = startX + dx
                    p.y = startY + dy
                    runCatching { windowManager?.updateViewLayout(orb, p) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) toggleOverlayExpanded()
                    true
                }
                else -> false
            }
        }
        return orb
    }

    private fun buildExpandedPill(): View {
        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = 20f * density
                setColor(Color.parseColor("#F20B1320"))
                setStroke((1.5f * density).toInt(), Color.parseColor("#00E5FF"))
            }
            elevation = 16f * density
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val title = TextView(this).apply {
            text = "JARVIS"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val aiChip = TextView(this).apply {
            text = "AI: ${container.activeProvider.value.shortName} ▾"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 12f * density
                setColor(Color.parseColor("#1D2D44"))
            }
            setOnClickListener {
                val modes = AiProvider.selectableModes
                val nextIdx = (modes.indexOf(container.activeProvider.value) + 1) % modes.size
                val next = modes[nextIdx]
                container.setActiveProvider(next)
                container.speak("Switched to ${next.shortName}")
            }
        }
        activeAiChipView = aiChip

        val closeBtn = TextView(this).apply {
            text = "  ✕"
            setTextColor(Color.parseColor("#9FB0C8"))
            textSize = 16f
            setOnClickListener { toggleOverlayExpanded() }
        }
        header.addView(title)
        header.addView(aiChip)
        header.addView(closeBtn)
        panel.addView(header)

        val input = EditText(this).apply {
            hint = "Ask or command (e.g. switch to Claude)..."
            setHintTextColor(Color.parseColor("#6D809B"))
            setTextColor(Color.WHITE)
            textSize = 13f
            inputType = InputType.TYPE_CLASS_TEXT
            minWidth = (280 * density).toInt()
            background = GradientDrawable().apply {
                cornerRadius = 12f * density
                setColor(Color.parseColor("#121D2E"))
            }
            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * density).toInt() }
        }
        panel.addView(input)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * density).toInt() }
        }

        fun makeActionBtn(label: String, bgHex: String, onClick: () -> Unit): Button =
            Button(this).apply {
                text = label
                isAllCaps = false
                textSize = 11f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = 10f * density
                    setColor(Color.parseColor(bgHex))
                }
                layoutParams = LinearLayout.LayoutParams(0, (36 * density).toInt(), 1f).apply {
                    marginEnd = (4 * density).toInt()
                }
                setOnClickListener { onClick() }
            }

        actions.addView(makeActionBtn("Mic", "#125E75") {
            toggleOverlayExpanded()
            startSingleListen()
        })
        actions.addView(makeActionBtn("Clip", "#1D2D44") {
            val clip = PortalAuthLauncher.readClipboard(this)
            if (clip.isNotBlank()) input.setText("Summarize this: $clip")
        })
        actions.addView(makeActionBtn("Send", "#008EA8") {
            val q = input.text?.toString().orEmpty().trim()
            if (q.isNotBlank()) {
                container.processUserInput(q, fromVoice = false)
                input.setText("")
                toggleOverlayExpanded()
            }
        })
        actions.addView(makeActionBtn("Open", "#263854") {
            toggleOverlayExpanded()
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            )
        })
        panel.addView(actions)
        return panel
    }

    private fun toggleOverlayExpanded() {
        val old = floatingRoot ?: return
        val params = overlayParams ?: return
        runCatching { windowManager?.removeView(old) }
        isOverlayExpanded = !isOverlayExpanded
        if (isOverlayExpanded) {
            params.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            floatingRoot = buildExpandedPill()
        } else {
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            activeAiChipView = null
            floatingRoot = buildCollapsedBubble()
        }
        runCatching { windowManager?.addView(floatingRoot, params) }
    }

    // ---- Notifications ----

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_always_on),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.channel_always_on_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val listenPending = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisForegroundService::class.java).apply { action = ACTION_LISTEN_ONCE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hudPending = PendingIntent.getService(
            this,
            2,
            Intent(this, JarvisForegroundService::class.java).apply {
                action = if (floatingRoot == null) ACTION_SHOW_HUD else ACTION_HIDE_HUD
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this,
            3,
            Intent(this, JarvisForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val active = container.activeProvider.value.shortName
        val voice = if (container.settings.continuousVoiceEnabled) "Wake ON" else "Tap to speak"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_jarvis)
            .setContentTitle("JARVIS Active • $active")
            .setContentText("Always-on on Xiaomi Pad 6 • $voice")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setColor(0xFF00E5FF.toInt())
            .setContentIntent(openPending)
            .addAction(0, "Speak", listenPending)
            .addAction(0, if (floatingRoot == null) "Show HUD" else "Hide HUD", hudPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(NOTIF_ID, buildNotification()) }
    }

    override fun onDestroy() {
        stopContinuousVoice()
        removeFloatingOverlay()
        container.setServiceRunning(false)
        container.database.addLog("SERVICE", "Always-on foreground service stopped.")
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "jarvis_always_on"
        const val NOTIF_ID = 1001
        const val ACTION_START = "com.jarvis.pad6.ACTION_START"
        const val ACTION_STOP = "com.jarvis.pad6.ACTION_STOP"
        const val ACTION_LISTEN_ONCE = "com.jarvis.pad6.ACTION_LISTEN_ONCE"
        const val ACTION_TOGGLE_CONTINUOUS = "com.jarvis.pad6.ACTION_TOGGLE_CONTINUOUS"
        const val ACTION_SHOW_HUD = "com.jarvis.pad6.ACTION_SHOW_HUD"
        const val ACTION_HIDE_HUD = "com.jarvis.pad6.ACTION_HIDE_HUD"
    }
}
