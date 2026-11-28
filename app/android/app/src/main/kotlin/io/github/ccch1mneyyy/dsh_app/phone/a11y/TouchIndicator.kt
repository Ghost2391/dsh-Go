package io.github.ccch1mneyyy.dsh_app.phone.a11y

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import io.github.ccch1mneyyy.dsh_app.R
import kotlin.math.roundToInt

/**
 * Where DSH is operating the phone: a tap's ripple or a swipe's trail drawn on the person's screen
 * (「显示操作位置」, [OverlayPrefs.touchIndicator]). Its own full-screen `TYPE_ACCESSIBILITY_OVERLAY`
 * window, never touchable or focusable, over the bars and the cutout — the same window as [EdgeBeam].
 * [ControlOverlay] hides it for every screenshot and injected stroke and relays [showTap]/[showSwipe]
 * from the [Actuator] once a gesture has finished; with the setting off it never adds a window.
 * The cues' geometry and timing live in [TouchIndicatorSpec]; this class only attaches a view while
 * a cue is on screen, stops its frame callback and detaches it the moment the last one expires, and
 * never writes anything anywhere.
 */
internal class TouchIndicator(private val context: Context, private val wm: WindowManager) {
    private val view = IndicatorView(context)
    private val cues = ArrayList<TouchCue>()
    private var hidden = false
    private var enabled = true
    private var scheduled = false
    /** Set once the control is torn down: a late [showTap]/[showSwipe] must never attach a window. */
    @Volatile private var dead = false

    val root: View get() = view
    val attached: Boolean get() = view.isAttachedToWindow

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
    }

    private val frame = Choreographer.FrameCallback { onFrame() }

    /** A tap at ([x], [y]); [longPress] adds the hold ring. Ignored while the setting is off. */
    fun showTap(x: Float, y: Float, longPress: Boolean) {
        if (dead || !enabled) return
        val now = SystemClock.uptimeMillis()
        cues.add(TouchIndicatorSpec.tapCue(x, y, longPress, now, OverlayMotion.on()))
        present()
    }

    /** A swipe from ([x1], [y1]) to ([x2], [y2]) over [durationMs], as the injected stroke ran. */
    fun showSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long) {
        if (dead || !enabled) return
        val now = SystemClock.uptimeMillis()
        cues.add(TouchIndicatorSpec.swipeCue(x1, y1, x2, y2, durationMs, now, OverlayMotion.on()))
        present()
    }

    /** Every screenshot and injected stroke: the marks are not drawn (never in a screenshot). */
    fun setHidden(hidden: Boolean) {
        this.hidden = hidden
        if (attached) view.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    /** 「显示操作位置」: off takes any mark away at once and stops adding windows. */
    fun setEnabled(enabled: Boolean) {
        if (this.enabled == enabled) return
        this.enabled = enabled
        if (!enabled) clear()
    }

    /** The control goes: no cue outlives it. */
    fun clear() {
        cues.clear()
        detach()
        view.invalidate()
    }

    /** The control is torn down for good: [clear] now, and refuse any [showTap]/[showSwipe] still queued. */
    fun shutdown() {
        dead = true
        clear()
    }

    /** A rotation or a new display size. */
    fun relayout() {
        if (!attached) return
        fitScreen()
        try { wm.updateViewLayout(view, params) } catch (e: Exception) { Log.w(TAG, "touch indicator update failed", e) }
    }

    /** Shows the window (only while a cue is alive) and starts its frames. */
    private fun present() {
        if (!ensureAttached()) { cues.clear(); return }
        view.invalidate()
        schedule()
    }

    private fun ensureAttached(): Boolean {
        if (dead) return false
        if (attached) return true
        view.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        fitScreen()
        params.title = runCatching { context.getString(R.string.overlay_window_title) }.getOrDefault(TITLE_FALLBACK)
        return try {
            wm.addView(view, params)
            true
        } catch (e: Exception) {
            Log.w(TAG, "touch indicator addView failed", e)
            false
        }
    }

    /** The display's full size, bars and cutout included. */
    private fun fitScreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            params.width = b.width()
            params.height = b.height()
        } else {
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.MATCH_PARENT
        }
    }

    private fun schedule() {
        if (scheduled || !attached) return
        scheduled = true
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun onFrame() {
        scheduled = false
        if (!attached) return
        val now = SystemClock.uptimeMillis()
        val motion = OverlayMotion.on()
        // progress() is null once a cue is over: it is dropped and its frames stop with the last one.
        cues.removeAll { TouchIndicatorSpec.progress(it, now, motion) == null }
        view.invalidate()
        if (cues.isEmpty()) { detach(); return }
        schedule()
    }

    private fun detach() {
        if (scheduled) {
            Choreographer.getInstance().removeFrameCallback(frame)
            scheduled = false
        }
        if (!view.isAttachedToWindow) return
        try { wm.removeView(view) } catch (e: Exception) { Log.w(TAG, "touch indicator removeView failed", e) }
    }

    /** Draws the live cues: the tap's core and ripple, or the swipe's trail, moving point and end ring. */
    private inner class IndicatorView(context: Context) : View(context) {
        private val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        private val accent = if (dark) OverlayPalette.DARK.accent else OverlayPalette.LIGHT.accent
        private val bright = mix(accent, Color.WHITE, 0.55f)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val now = SystemClock.uptimeMillis()
            val motion = OverlayMotion.on()
            for (cue in cues) {
                when (cue) {
                    is TouchCue.Tap -> drawTap(canvas, cue, now, motion)
                    is TouchCue.Swipe -> drawSwipe(canvas, cue, now, motion)
                }
            }
        }

        private fun drawTap(canvas: Canvas, cue: TouchCue.Tap, now: Long, motion: Boolean) {
            val p = TouchIndicatorSpec.progress(cue, now, motion) ?: return
            val a = TouchIndicatorSpec.alpha(p, motion)
            if (a <= ALPHA_FLOOR) return
            val core = dp(CORE_RADIUS_DP)
            // 8 dp → 28 dp across: the ripple opens as the core fades.
            val ripple = core + (dp(RIPPLE_MAX_RADIUS_DP) - core) * p
            stroke.strokeWidth = dp(5f)
            stroke.color = alphaOf(accent, a * 0.3f)
            canvas.drawCircle(cue.x, cue.y, ripple, stroke)
            stroke.strokeWidth = dp(1.8f)
            stroke.color = alphaOf(bright, a * 0.9f)
            canvas.drawCircle(cue.x, cue.y, ripple, stroke)
            if (cue.longPress) {
                // Held still: a ring outside the core says the press is lasting.
                stroke.strokeWidth = dp(2f)
                stroke.color = alphaOf(bright, a * 0.55f)
                canvas.drawCircle(cue.x, cue.y, dp(HOLD_RING_RADIUS_DP), stroke)
            }
            fill.color = alphaOf(accent, a)
            canvas.drawCircle(cue.x, cue.y, core, fill)
            fill.color = alphaOf(Color.WHITE, a * 0.85f)
            canvas.drawCircle(cue.x, cue.y, core * 0.42f, fill)
        }

        private fun drawSwipe(canvas: Canvas, cue: TouchCue.Swipe, now: Long, motion: Boolean) {
            val p = TouchIndicatorSpec.progress(cue, now, motion) ?: return
            val a = TouchIndicatorSpec.alpha(p, motion)
            if (a <= ALPHA_FLOOR) return
            val (mx, my) = TouchIndicatorSpec.lerpPoint(cue, p)
            // The whole trail faintly, the travelled part brighter; round caps round it off.
            stroke.strokeWidth = dp(5f)
            stroke.color = alphaOf(accent, a * 0.3f)
            canvas.drawLine(cue.x1, cue.y1, cue.x2, cue.y2, stroke)
            stroke.strokeWidth = dp(2f)
            stroke.color = alphaOf(bright, a * 0.7f)
            canvas.drawLine(cue.x1, cue.y1, mx, my, stroke)
            // Where the finger started.
            fill.color = alphaOf(accent, a * 0.55f)
            canvas.drawCircle(cue.x1, cue.y1, dp(3f), fill)
            // The end ring, brightest once the finger has arrived.
            val end = dp(END_RING_RADIUS_DP)
            stroke.strokeWidth = dp(5f)
            stroke.color = alphaOf(accent, a * 0.35f)
            canvas.drawCircle(cue.x2, cue.y2, end, stroke)
            stroke.strokeWidth = dp(2f)
            stroke.color = alphaOf(bright, a * (0.35f + 0.65f * p))
            canvas.drawCircle(cue.x2, cue.y2, end, stroke)
            // The moving point, stopping at the end for the last part of the cue.
            fill.color = alphaOf(accent, a)
            canvas.drawCircle(mx, my, dp(5f), fill)
            fill.color = alphaOf(Color.WHITE, a * 0.85f)
            canvas.drawCircle(mx, my, dp(2f), fill)
        }

        private fun dp(v: Float): Float = context.dpf(v)

        private fun alphaOf(color: Int, a: Float): Int =
            (color and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).roundToInt() shl 24)

        private fun mix(from: Int, to: Int, share: Float): Int {
            fun ch(shift: Int) = (((from shr shift and 0xFF) * (1 - share)) + ((to shr shift and 0xFF) * share))
                .roundToInt().coerceIn(0, 255)
            return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
    }

    companion object {
        private const val TAG = "DshA11y"
        private const val TITLE_FALLBACK = "DSH Go"
        private const val ALPHA_FLOOR = 0.01f

        /** The core dot's radius: 8 dp across, as the design says. */
        private const val CORE_RADIUS_DP = 4f

        /** The tap ripple's last radius: 28 dp across. */
        private const val RIPPLE_MAX_RADIUS_DP = 14f

        /** The long press's second, still ring. */
        private const val HOLD_RING_RADIUS_DP = 10f

        /** The swipe's end ring. */
        private const val END_RING_RADIUS_DP = 9f
    }
}
