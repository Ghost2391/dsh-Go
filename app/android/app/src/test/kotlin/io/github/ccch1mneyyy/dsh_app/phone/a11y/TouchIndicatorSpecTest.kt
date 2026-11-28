package io.github.ccch1mneyyy.dsh_app.phone.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchIndicatorSpecTest {
    @Test
    fun `tap cue progresses from 0 to 1 and expires after duration`() {
        val cue = TouchIndicatorSpec.tapCue(120f, 240f, longPress = false, startedAtMs = 1_000L)
        assertEquals(0f, TouchIndicatorSpec.progress(cue, 1_000L, motionOn = true)!!, 0.001f)
        val mid = TouchIndicatorSpec.progress(cue, 1_000L + cue.durationMs / 2, motionOn = true)!!
        assertTrue(mid in 0.45f..0.55f)
        assertNull(TouchIndicatorSpec.progress(cue, 1_000L + cue.durationMs + 1L, motionOn = true))
    }

    @Test
    fun `reduced motion uses fixed 220ms window and constant alpha`() {
        val cue = TouchIndicatorSpec.swipeCue(10f, 20f, 110f, 220f, gestureDurationMs = 350L, startedAtMs = 500L, motionOn = false)
        assertEquals(220L, cue.durationMs)
        val p = TouchIndicatorSpec.progress(cue, 600L, motionOn = false)!!
        assertEquals(1f, TouchIndicatorSpec.alpha(p, motionOn = false), 0.001f)
        assertNull(TouchIndicatorSpec.progress(cue, 721L, motionOn = false))
    }

    @Test
    fun `swipe lerps coordinates monotonically and holds at endpoint`() {
        val cue = TouchIndicatorSpec.swipeCue(0f, 100f, 200f, 300f, gestureDurationMs = 300L, startedAtMs = 0L)
        val (x0, y0) = TouchIndicatorSpec.lerpPoint(cue, 0f)
        assertEquals(0f, x0, 0.01f)
        assertEquals(100f, y0, 0.01f)

        val (xMid, yMid) = TouchIndicatorSpec.lerpPoint(cue, 0.325f)
        assertEquals(100f, xMid, 0.01f)
        assertEquals(200f, yMid, 0.01f)

        val (xEnd, yEnd) = TouchIndicatorSpec.lerpPoint(cue, 0.65f)
        assertEquals(200f, xEnd, 0.01f)
        assertEquals(300f, yEnd, 0.01f)

        val (xHold, yHold) = TouchIndicatorSpec.lerpPoint(cue, 1.0f)
        assertEquals(200f, xHold, 0.01f)
        assertEquals(300f, yHold, 0.01f)
    }
}
