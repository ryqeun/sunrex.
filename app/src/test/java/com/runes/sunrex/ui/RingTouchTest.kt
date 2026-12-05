package com.runes.sunrex.ui

import android.view.KeyEvent
import android.view.MotionEvent
import com.runes.sunrex.alarm.LogSince
import com.runes.sunrex.alarm.RingState
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** H1 / H3: on the ring screen, volume keys do nothing and touches through another app's window are dropped. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RingTouchTest {
    @After fun reset() {
        RingState.ringing.value = false
    }

    @Test
    fun obscuredTouchIsDroppedAndExplained() {
        RingState.ringing.value = true
        val a = Robolectric.buildActivity(RingActivity::class.java).setup().get()
        val log = LogSince(a) // only this test's lines (EventLog is process-wide)
        val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0 })
        val coords = arrayOf(
            MotionEvent.PointerCoords().apply {
                x = 10f
                y = 10f
            }
        )
        val ev = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 1, props, coords, 0, 0, 1f, 1f, 0, 0, 0, MotionEvent.FLAG_WINDOW_IS_OBSCURED)
        assertTrue(a.dispatchTouchEvent(ev))
        assertTrue(log.exactly("touch blocked"))
    }

    @Test
    fun volumeKeysAreEatenOnlyWhileRinging() {
        RingState.ringing.value = true
        val a = Robolectric.buildActivity(RingActivity::class.java).setup().get()
        assertTrue(a.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)))
        RingState.ringing.value = false
        assertFalse(a.onKeyDown(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)))
    }
}
