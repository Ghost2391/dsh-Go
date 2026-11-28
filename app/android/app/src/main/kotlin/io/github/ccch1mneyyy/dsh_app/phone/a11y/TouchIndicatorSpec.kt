package io.github.ccch1mneyyy.dsh_app.phone.a11y

sealed interface TouchCue {
    val startedAtMs: Long
    val durationMs: Long

    data class Tap(
        val x: Float,
        val y: Float,
        val longPress: Boolean,
        override val startedAtMs: Long,
        override val durationMs: Long,
    ) : TouchCue

    data class Swipe(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        override val startedAtMs: Long,
        override val durationMs: Long,
    ) : TouchCue
}

internal object TouchIndicatorSpec {
    const val TAP_ANIM_MS = 320L
    const val LONG_TAP_ANIM_MS = 460L
    const val SWIPE_TAIL_MS = 260L
    const val REDUCED_MOTION_MS = 220L

    fun tapCue(
        x: Float,
        y: Float,
        longPress: Boolean,
        startedAtMs: Long,
        motionOn: Boolean = true,
    ): TouchCue.Tap {
        val dur = if (!motionOn) REDUCED_MOTION_MS else if (longPress) LONG_TAP_ANIM_MS else TAP_ANIM_MS
        return TouchCue.Tap(x, y, longPress, startedAtMs, dur)
    }

    fun swipeCue(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        gestureDurationMs: Long,
        startedAtMs: Long,
        motionOn: Boolean = true,
    ): TouchCue.Swipe {
        val dur = if (!motionOn) REDUCED_MOTION_MS else (gestureDurationMs.coerceIn(180L, 1200L) + SWIPE_TAIL_MS)
        return TouchCue.Swipe(x1, y1, x2, y2, startedAtMs, dur)
    }

    fun progress(cue: TouchCue, nowMs: Long, motionOn: Boolean): Float? {
        val elapsed = nowMs - cue.startedAtMs
        if (elapsed < 0L || elapsed > cue.durationMs) return null
        if (!motionOn) return 1f
        return (elapsed.toFloat() / cue.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
    }

    fun alpha(progress: Float, motionOn: Boolean): Float {
        if (!motionOn) return 1f
        // 前 60% 保持高可见，后 40% 线性淡出
        return if (progress < 0.6f) 1f else ((1f - progress) / 0.4f).coerceIn(0f, 1f)
    }

    fun lerpPoint(swipe: TouchCue.Swipe, progress: Float): Pair<Float, Float> {
        // 前半程沿轨迹滑动，后半程停在终点供人看清落点
        val moveP = (progress / 0.65f).coerceIn(0f, 1f)
        val x = swipe.x1 + (swipe.x2 - swipe.x1) * moveP
        val y = swipe.y1 + (swipe.y2 - swipe.y1) * moveP
        return x to y
    }
}
