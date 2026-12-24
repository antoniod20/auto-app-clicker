package com.windclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.math.abs

class WordFinderService : AccessibilityService() {

    private lateinit var prefs: Prefs
    private lateinit var windowManager: WindowManager
    private var overlay: View? = null
    private var messageView: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private val loopHandler = Handler(Looper.getMainLooper())
    private var autoClickRunning = false
    private var autoClickAttempt = 0
    private var autoClickInError = false
    private val textRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    private class Match(val word: String, val bounds: Rect, val node: AccessibilityNodeInfo?)

    // Parsed notes, kept while the file doesn't change: continuous mode searches several times a second.
    private var matcher: Pair<String, NoteMatcher>? = null

    override fun onServiceConnected() {
        prefs = Prefs(this)
        windowManager = getSystemService(WindowManager::class.java)
        prefs.setOnEnabledChanged { enabled -> if (!enabled) hideOverlay() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val targets = prefs.targetPackages
        val foreground = foregroundAppPackage()
        when {
            !prefs.enabled || targets.isEmpty() -> hideOverlay()
            foreground == null -> Unit
            foreground in targets -> showOverlay()
            else -> hideOverlay()
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        hideOverlay()
        super.onDestroy()
    }

    private fun appWindows(): List<AccessibilityWindowInfo> =
        windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }

    // Keyboard, status bar and our own overlay are not TYPE_APPLICATION windows,
    // so they don't make the button disappear.
    private fun foregroundAppPackage(): String? {
        val appWindows = appWindows()
        val window = appWindows.firstOrNull { it.isActive } ?: appWindows.firstOrNull()
        return window?.root?.packageName?.toString()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlay() {
        if (overlay != null) return
        val density = resources.displayMetrics.density
        val size = (52 * density).toInt()

        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = prefs.overlayX ?: (16 * density).toInt()
            y = prefs.overlayY ?: (240 * density).toInt()
        }

        val button = ImageView(this).apply {
            setImageResource(R.drawable.ic_search)
            val pad = (14 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(context, R.color.overlay_button))
            }
            elevation = 6 * density
            alpha = 0.9f
            contentDescription = getString(R.string.app_name)
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startX = 0
        var startY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragging = false
        var longPressed = false
        val longPress = Runnable {
            longPressed = true
            showDiagnostics()
        }
        button.setOnTouchListener { view, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x; startY = params.y
                    downRawX = ev.rawX; downRawY = ev.rawY
                    dragging = false
                    longPressed = false
                    view.postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) dragging = true
                    if (dragging) {
                        view.removeCallbacks(longPress)
                        // Gravity END: x grows towards the left.
                        params.x = startX - dx.toInt()
                        params.y = startY + dy.toInt()
                        windowManager.updateViewLayout(view, params)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    view.removeCallbacks(longPress)
                    if (dragging) {
                        prefs.overlayX = params.x.coerceAtLeast(0)
                        prefs.overlayY = params.y.coerceAtLeast(0)
                    } else if (!longPressed) {
                        onOverlayClick()
                    }
                }
            }
            true
        }

        windowManager.addView(button, params)
        overlay = button
    }

    private fun setOverlayColor(colorRes: Int) {
        (overlay?.background as? GradientDrawable)?.setColor(ContextCompat.getColor(this, colorRes))
    }

    private fun hideOverlay() {
        stopAutoClick()
        overlay?.let { runCatching { windowManager.removeView(it) } }
        overlay = null
    }

    private fun onOverlayClick() {
        if (autoClickRunning) {
            stopAutoClick()
            toast("Click continuo fermato")
            return
        }
        if (prefs.loadWords().isEmpty()) {
            toast("Nessuna parola: seleziona un file valido nell'app")
            return
        }
        when (prefs.mode) {
            ClickMode.AUTO_CLICK -> startAutoClick()
            ClickMode.CLICK -> search { matches, note -> report(matches, note, click = true) }
            ClickMode.TOAST -> search { matches, note -> report(matches, note, click = false) }
        }
    }

    private fun report(matches: List<Match>, note: String?, click: Boolean) {
        when {
            click && matches.size == 1 -> {
                perform(matches.single())
                toast("Cliccato: ${matches.single().word}")
            }
            else -> {
                // In click mode nothing or several candidates means it can't click: the user has to step in.
                if (click) vibrate()
                toast(if (matches.isEmpty()) note ?: "Nessuna risposta trovata" else describe(matches))
            }
        }
    }

    private fun startAutoClick() {
        autoClickRunning = true
        autoClickAttempt = 0
        autoClickInError = false
        setOverlayColor(R.color.overlay_button_running)
        toast("Click continuo avviato: ripremi il pulsante per fermarlo")
        loopHandler.post(::autoClickTick)
    }

    private fun stopAutoClick() {
        autoClickRunning = false
        loopHandler.removeCallbacksAndMessages(null)
        setOverlayColor(R.color.overlay_button)
    }

    // The next tick is scheduled only after the search completes, so a slow OCR pass never overlaps the next one.
    private fun autoClickTick() {
        if (!autoClickRunning) return
        autoClickAttempt++
        search { matches, _ ->
            if (!autoClickRunning) return@search
            val attempt = "Tentativo $autoClickAttempt"
            if (matches.size == 1) {
                perform(matches.single())
                toast("$attempt: cliccato ${matches.single().word}")
                autoClickInError = false
            } else {
                // Vibrate only when the error starts: with short intervals a buzz on every tick would never stop.
                if (!autoClickInError) vibrate()
                autoClickInError = true
                toast(
                    if (matches.isEmpty()) "$attempt: nessuna risposta trovata"
                    else "$attempt: più corrispondenze (${describe(matches)})",
                )
            }
            loopHandler.postDelayed(::autoClickTick, prefs.autoClickIntervalMs)
        }
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        val effect = VibrationEffect.createOneShot(3000, VibrationEffect.DEFAULT_AMPLITUDE)
        // Alarm usage so the vibration isn't dropped as background haptics.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    // Long-press on the button: shows what the service actually sees, to debug "word not found" on other phones.
    private fun showDiagnostics() {
        val nodes = mutableListOf<Pair<String, AccessibilityNodeInfo>>()
        appWindows().forEach { window -> window.root?.let { collectTextNodes(it, nodes) } }
        val words = prefs.loadWords()
        val texts = nodes.map { it.first.replace('\n', ' ').take(30) }.distinct()
        toast(
            buildString {
                appendLine("App: ${foregroundAppPackage() ?: "?"} · Android ${Build.VERSION.RELEASE}")
                appendLine("Righe nel file: ${words.size} " + words.take(5).joinToString(", ") { "\"$it\"(${it.length})" })
                appendLine("Testi letti a schermo: ${texts.size}")
                append(texts.take(15).joinToString(" | "))
            },
            durationMs = 12_000,
        )
    }

    private fun notes(): NoteMatcher {
        val text = prefs.readText().orEmpty()
        matcher?.let { (source, parsed) -> if (source == text) return parsed }
        return NoteMatcher(text).also { matcher = text to it }
    }

    private fun search(onResult: (matches: List<Match>, note: String?) -> Unit) {
        val nodes = mutableListOf<Pair<String, AccessibilityNodeInfo>>()
        appWindows().forEach { window -> window.root?.let { collectTextNodes(it, nodes) } }
        val visible = nodes.map { (text, node) -> Triple(text, node, Rect().also { node.getBoundsInScreen(it) }) }
            .filter { (_, _, bounds) -> isOnScreen(bounds) }

        val notes = notes()
        val matches = notes.find(visible.map { ScreenText(it.first) })
            .map { hit -> Match(hit.label, visible[hit.index].third, visible[hit.index].second) }
            .innermostOnly()

        if (matches.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            findWithOcr(notes, onResult)
        } else {
            onResult(matches, null)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun findWithOcr(notes: NoteMatcher, onResult: (List<Match>, String?) -> Unit) {
        // Our own message names the last clicked word: if it ends up in the image, OCR "finds" that
        // word again and the app taps the message instead of reporting that nothing was found.
        val window = appWindows().let { all -> all.firstOrNull { it.isActive } ?: all.firstOrNull() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && window != null) {
            // Captures the app's window alone, without anything drawn over it.
            val origin = Rect().also { window.getBoundsInScreen(it) }
            takeScreenshotOfWindow(window.id, mainExecutor, ocrCallback(notes, origin.left, origin.top, onResult))
        } else {
            // Full-screen capture: removing a view is asynchronous, so wait until it is off the screen.
            val wait = if (messageView != null) MESSAGE_REMOVAL_MS else 0L
            hideMessage()
            loopHandler.postDelayed({
                takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, ocrCallback(notes, 0, 0, onResult))
            }, wait)
        }
    }

    /** [left] and [top]: where the captured image starts on screen, to turn OCR boxes into tap positions. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun ocrCallback(notes: NoteMatcher, left: Int, top: Int, onResult: (List<Match>, String?) -> Unit) =
        object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val bitmap = result.hardwareBuffer.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                        ?.copy(Bitmap.Config.ARGB_8888, false)
                }
                if (bitmap == null) {
                    onResult(emptyList(), null)
                    return
                }
                textRecognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { text ->
                        val note = if (text.text.isBlank()) "Nessuna risposta trovata (OCR: nessun testo riconosciuto)" else null
                        val matches = matchOcrText(notes, text)
                        matches.forEach { it.bounds.offset(left, top) }
                        onResult(matches, note)
                    }
                    .addOnFailureListener {
                        onResult(emptyList(), "OCR non disponibile: il modello potrebbe essere ancora in download, riprova tra poco")
                    }
            }

            override fun onFailure(errorCode: Int) {
                onResult(
                    emptyList(),
                    if (errorCode == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) "Nessuna risposta trovata (schermo protetto, OCR non possibile)"
                    else "Nessuna risposta trovata (OCR: screenshot non riuscito, errore $errorCode)",
                )
            }
        }

    private fun matchOcrText(notes: NoteMatcher, text: Text): List<Match> {
        val texts = mutableListOf<ScreenText>()
        val lines = mutableListOf<Text.Line?>()
        val boxes = mutableListOf<Rect?>()
        for (block in text.textBlocks) {
            // A long question wraps: its first lines have no question mark but are still the question.
            val lastQuestionLine = block.lines.indexOfLast { '?' in it.text }
            block.lines.forEachIndexed { i, line ->
                texts += ScreenText(line.text, question = i <= lastQuestionLine)
                lines += line
                boxes += line.boundingBox
            }
            // A long answer wraps too.
            if (block.lines.size > 1) {
                texts += ScreenText(block.text)
                lines += null
                boxes += block.boundingBox
            }
        }
        return notes.find(texts).flatMap { hit ->
            val word = NoteMatcher.tokenize(hit.label)
            // A single word inside a longer line: tap the word, not the middle of the line.
            val elements = lines[hit.index]?.elements.orEmpty()
                .filter { hit.contained && NoteMatcher.tokenize(it.text) == word }
                .mapNotNull { it.boundingBox }
            elements.ifEmpty { listOfNotNull(boxes[hit.index]) }.map { Match(hit.label, Rect(it), node = null) }
        }.innermostOnly()
    }

    // A label and its container often both carry the same text: count them once, keeping the
    // smallest (innermost) one so the tap lands on the text itself and not on the container's center.
    private fun List<Match>.innermostOnly(): List<Match> =
        sortedBy { it.bounds.width().toLong() * it.bounds.height() }
            .fold(mutableListOf()) { kept, match ->
                val word = NoteMatcher.tokenize(match.word)
                if (kept.none { Rect.intersects(it.bounds, match.bounds) && NoteMatcher.tokenize(it.word) == word }) kept += match
                kept
            }

    // Nodes kept in the tree but scrolled away or hidden report empty or off-screen bounds.
    private fun isOnScreen(bounds: Rect): Boolean {
        val metrics = resources.displayMetrics
        return !bounds.isEmpty && Rect.intersects(bounds, Rect(0, 0, metrics.widthPixels, metrics.heightPixels))
    }

    private fun describe(matches: List<Match>): String =
        matches.groupingBy { it.word }.eachCount().entries
            .joinToString(", ") { (word, count) -> if (count > 1) "$word (x$count)" else word }

    private fun collectTextNodes(node: AccessibilityNodeInfo, out: MutableList<Pair<String, AccessibilityNodeInfo>>) {
        if (node.isVisibleToUser) {
            val text = node.text?.toString().takeUnless { it.isNullOrBlank() }
                ?: node.contentDescription?.toString().takeUnless { it.isNullOrBlank() }
            if (text != null) out += text to node
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectTextNodes(it, out) }
        }
    }

    private fun click(node: AccessibilityNodeInfo) {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            current = current.parent
        }
    }

    // A real tap on the text is what a finger does. ACTION_CLICK on the nearest clickable ancestor
    // can hit a whole container (or a WebView) and pick the wrong answer, so it is only a fallback.
    private fun perform(match: Match) {
        if (!tap(match.bounds)) match.node?.let(::click)
    }

    private fun tap(bounds: Rect): Boolean {
        if (bounds.isEmpty) return false
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    // A real Toast is suppressed by the system when the app's notifications are off
    // (default on Android 13+), so the message is drawn as an accessibility overlay instead.
    private fun hideMessage() {
        messageView?.let { runCatching { windowManager.removeView(it) } }
        messageView = null
        handler.removeCallbacksAndMessages(null)
    }

    private fun toast(message: String, durationMs: Long = 3500) {
        hideMessage()

        val density = resources.displayMetrics.density
        val view = TextView(this).apply {
            text = message
            setTextColor(Color.WHITE)
            textSize = 15f
            val padH = (20 * density).toInt()
            val padV = (12 * density).toInt()
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                cornerRadius = 24 * density
                setColor(0xE6323232.toInt())
            }
            maxWidth = (resources.displayMetrics.widthPixels * 0.85).toInt()
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (96 * density).toInt()
        }
        windowManager.addView(view, params)
        messageView = view
        handler.postDelayed({
            runCatching { windowManager.removeView(view) }
            if (messageView === view) messageView = null
        }, durationMs)
    }

    private companion object {
        const val MESSAGE_REMOVAL_MS = 300L
    }
}
