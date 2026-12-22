package com.example.automation

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView

enum class DiyaGlowMode {
    LISTENING,
    THINKING,
    SPEAKING,
    WORKING,
}

/**
 * Full-screen pass-through Gemini-style glowing edge aura overlay.
 *
 * The glowing border uses FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE so the user can tap, scroll,
 * type, and use every app underneath freely while Diya's luminous edge lighting stays visible.
 * A tiny floating status pill at the bottom edge is separately interactive to dismiss/stop.
 */
object DiyaGlowOverlayManager {
    private const val TAG = "DiyaGlowOverlay"
    private val mainHandler = Handler(Looper.getMainLooper())

    private var edgeView: GeminiEdgeGlowView? = null
    private var pillContainer: LinearLayout? = null
    private var pillTextView: TextView? = null
    private var windowManager: WindowManager? = null
    private var currentMode: DiyaGlowMode = DiyaGlowMode.LISTENING
    private var autoHideRunnable: Runnable? = null
    private var onPillDismiss: (() -> Unit)? = null

    @Volatile
    var isShowing: Boolean = false
        private set

    @Volatile
    private var isTaskPinned: Boolean = false

    @Volatile
    private var appContextRef: Context? = null

    fun setPinnedTask(active: Boolean) {
        isTaskPinned = active
        if (active) {
            mainHandler.post { cancelAutoHide() }
        }
    }

    fun show(
        mode: DiyaGlowMode,
        statusText: String = "",
        autoHideMs: Long = 0L,
        onDismiss: (() -> Unit)? = null,
    ) {
        val svc = DiyaAccessibilityService.instance
        if (svc != null) {
            mainHandler.post {
                showOnContext(svc, useAccessibilityType = true, mode = mode, statusText = statusText, autoHideMs = autoHideMs, onDismiss = onDismiss)
            }
            return
        }
        val fallbackCtx = appContextRef ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(fallbackCtx)) {
            return
        }
        mainHandler.post {
            showOnContext(fallbackCtx, useAccessibilityType = false, mode = mode, statusText = statusText, autoHideMs = autoHideMs, onDismiss = onDismiss)
        }
    }

    fun showFromService(
        context: Context,
        mode: DiyaGlowMode,
        statusText: String = "",
        autoHideMs: Long = 0L,
        onDismiss: (() -> Unit)? = null,
    ) {
        appContextRef = context.applicationContext
        val svc = DiyaAccessibilityService.instance
        if (svc != null) {
            mainHandler.post {
                showOnContext(svc, useAccessibilityType = true, mode = mode, statusText = statusText, autoHideMs = autoHideMs, onDismiss = onDismiss)
            }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            return
        }
        mainHandler.post {
            showOnContext(context, useAccessibilityType = false, mode = mode, statusText = statusText, autoHideMs = autoHideMs, onDismiss = onDismiss)
        }
    }

    fun updateStatus(mode: DiyaGlowMode, statusText: String) {
        if (!isShowing) {
            show(mode, statusText)
            return
        }
        mainHandler.post {
            currentMode = mode
            edgeView?.setMode(mode)
            if (statusText.isNotBlank()) {
                pillTextView?.text = "✦  $statusText"
            }
            applyPillStyle(mode)
        }
    }

    fun hide(force: Boolean = false) {
        if (!force && (isTaskPinned || DiyaAccessibilityService.hasActiveWatcher())) {
            return
        }
        mainHandler.post {
            if (!force && (isTaskPinned || DiyaAccessibilityService.hasActiveWatcher())) {
                return@post
            }
            if (force) isTaskPinned = false
            cancelAutoHide()
            removeViews()
            isShowing = false
            onPillDismiss = null
        }
    }

    private fun showOnContext(
        context: Context,
        useAccessibilityType: Boolean,
        mode: DiyaGlowMode,
        statusText: String,
        autoHideMs: Long,
        onDismiss: (() -> Unit)?,
    ) {
        cancelAutoHide()
        currentMode = mode
        if (onDismiss != null) onPillDismiss = onDismiss

        val wm = windowManager ?: (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).also {
            windowManager = it
        }
        val windowType = when {
            useAccessibilityType -> WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else -> @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        }

        val label = statusText.ifBlank {
            when (mode) {
                DiyaGlowMode.LISTENING -> "Diya sun rahi hai..."
                DiyaGlowMode.THINKING -> "Diya soch rahi hai..."
                DiyaGlowMode.SPEAKING -> "Diya bol rahi hai..."
                DiyaGlowMode.WORKING -> "Diya kaam kar rahi hai..."
            }
        }

        if (edgeView == null) {
            val glow = GeminiEdgeGlowView(context, mode)
            val edgeParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val addedEdge = runCatching {
                wm.addView(glow, edgeParams)
                glow.startAnim()
                true
            }.onFailure {
                Log.w(TAG, "Failed to add edge glow overlay", it)
            }.getOrDefault(false)
            if (addedEdge) {
                edgeView = glow
            }
        } else {
            edgeView?.setMode(mode)
        }

        if (pillContainer == null) {
            val density = context.resources.displayMetrics.density
            val hPad = (16f * density).toInt()
            val vPad = (8f * density).toInt()
            val tv = TextView(context).apply {
                text = "✦  $label"
                setTextColor(Color.WHITE)
                textSize = 13f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                maxWidth = (310f * density).toInt()
                gravity = Gravity.CENTER
            }
            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(hPad, vPad, hPad, vPad)
                elevation = 10f * density
                addView(tv)
            }
            val pillParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                windowType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = (42f * density).toInt()
            }
            val addedPill = runCatching {
                wm.addView(container, pillParams)
                true
            }.onFailure {
                Log.w(TAG, "Failed to add glow status pill", it)
            }.getOrDefault(false)
            if (addedPill) {
                pillContainer = container
                pillTextView = tv
                applyPillStyle(mode)
            }
        } else {
            pillTextView?.text = "✦  $label"
            applyPillStyle(mode)
        }

        isShowing = edgeView != null || pillContainer != null
        if (autoHideMs > 0L && !isTaskPinned && !DiyaAccessibilityService.hasActiveWatcher()) {
            val r = Runnable { hide(force = false) }
            autoHideRunnable = r
            mainHandler.postDelayed(r, autoHideMs)
        }
    }

    private fun applyPillStyle(mode: DiyaGlowMode) {
        val container = pillContainer ?: return
        val density = container.resources.displayMetrics.density
        val strokeColor = when (mode) {
            DiyaGlowMode.LISTENING -> Color.parseColor("#38BDF8")
            DiyaGlowMode.THINKING -> Color.parseColor("#C084FC")
            DiyaGlowMode.SPEAKING -> Color.parseColor("#FBBF24")
            DiyaGlowMode.WORKING -> Color.parseColor("#34D399")
        }
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * density
            setColor(Color.parseColor("#D90B1020"))
            setStroke((1.8f * density).toInt().coerceAtLeast(2), strokeColor)
        }
        container.background = bg
    }

    private fun cancelAutoHide() {
        autoHideRunnable?.let { mainHandler.removeCallbacks(it) }
        autoHideRunnable = null
    }

    private fun removeViews() {
        val wm = windowManager
        edgeView?.let { v ->
            v.stopAnim()
            runCatching { wm?.removeView(v) }
        }
        pillContainer?.let { v ->
            runCatching { wm?.removeView(v) }
        }
        edgeView = null
        pillContainer = null
        pillTextView = null
        windowManager = null
    }
}

/**
 * High-brightness, 60fps animated Gemini-style luminous edge border & bottom cosmic wave.
 */
class GeminiEdgeGlowView(
    context: Context,
    private var mode: DiyaGlowMode,
) : View(context) {

    private var phase = 0f
    private var pulse = 0f
    private var animator: ValueAnimator? = null
    private val density = context.resources.displayMetrics.density

    private val outerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 22f * density
        maskFilter = BlurMaskFilter(24f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val innerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6.5f * density
        maskFilter = BlurMaskFilter(6f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val crispEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }

    private val bottomWavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        maskFilter = BlurMaskFilter(36f * density, BlurMaskFilter.Blur.NORMAL)
    }

    private val borderRect = RectF()

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setMode(newMode: DiyaGlowMode) {
        if (mode != newMode) {
            mode = newMode
            invalidate()
        }
    }

    fun startAnim() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2800L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                phase = anim.animatedValue as Float
                pulse = (0.5f + 0.5f * kotlin.math.sin(phase * 2.0 * Math.PI)).toFloat()
                invalidate()
            }
            start()
        }
    }

    fun stopAnim() {
        animator?.cancel()
        animator = null
    }

    override fun onDetachedFromWindow() {
        stopAnim()
        super.onDetachedFromWindow()
    }

    private fun paletteForMode(): IntArray = when (mode) {
        DiyaGlowMode.LISTENING -> intArrayOf(
            Color.parseColor("#00E5FF"),
            Color.parseColor("#3B82F6"),
            Color.parseColor("#A855F7"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#38BDF8"),
            Color.parseColor("#00E5FF"),
        )
        DiyaGlowMode.THINKING -> intArrayOf(
            Color.parseColor("#C084FC"),
            Color.parseColor("#6366F1"),
            Color.parseColor("#22D3EE"),
            Color.parseColor("#FBBF24"),
            Color.parseColor("#F472B6"),
            Color.parseColor("#C084FC"),
        )
        DiyaGlowMode.SPEAKING -> intArrayOf(
            Color.parseColor("#FDE047"),
            Color.parseColor("#FB923C"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#8B5CF6"),
            Color.parseColor("#38BDF8"),
            Color.parseColor("#FDE047"),
        )
        DiyaGlowMode.WORKING -> intArrayOf(
            Color.parseColor("#10B981"),
            Color.parseColor("#00E5FF"),
            Color.parseColor("#3B82F6"),
            Color.parseColor("#34D399"),
            Color.parseColor("#6EE7B7"),
            Color.parseColor("#10B981"),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val colors = paletteForMode()
        val sweep = SweepGradient(w * 0.5f, h * 0.5f, colors, null)
        val matrix = android.graphics.Matrix()
        matrix.postRotate(phase * 360f, w * 0.5f, h * 0.5f)
        sweep.setLocalMatrix(matrix)

        val cornerR = 32f * density
        val insetOuter = 2f * density
        borderRect.set(insetOuter, insetOuter, w - insetOuter, h - insetOuter)

        outerGlowPaint.shader = sweep
        outerGlowPaint.alpha = (155 + (75 * pulse)).toInt().coerceIn(130, 240)
        outerGlowPaint.strokeWidth = (18f + 8f * pulse) * density
        canvas.drawRoundRect(borderRect, cornerR, cornerR, outerGlowPaint)

        innerGlowPaint.shader = sweep
        innerGlowPaint.alpha = (210 + (45 * pulse)).toInt().coerceIn(180, 255)
        canvas.drawRoundRect(borderRect, cornerR, cornerR, innerGlowPaint)

        crispEdgePaint.shader = sweep
        crispEdgePaint.alpha = 250
        canvas.drawRoundRect(borderRect, cornerR, cornerR, crispEdgePaint)

        // Luminous bottom Gemini-style breathing wave arc
        val waveHeight = (88f + 28f * pulse) * density
        val shift = (phase - 0.5f) * w * 0.6f
        val bottomGrad = LinearGradient(
            shift, h - waveHeight, w + shift, h,
            intArrayOf(colors[0], colors[2], colors[3], colors[1]),
            null,
            Shader.TileMode.MIRROR,
        )
        bottomWavePaint.shader = bottomGrad
        bottomWavePaint.alpha = (115 + (55 * pulse)).toInt().coerceIn(90, 180)
        canvas.drawOval(
            -w * 0.12f,
            h - waveHeight * 0.65f,
            w * 1.12f,
            h + waveHeight * 0.85f,
            bottomWavePaint,
        )
    }
}
