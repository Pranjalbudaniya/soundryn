package com.soundryn.music.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerStateTest {

    @Test
    fun formatTimeUnderAnHour() {
        assertEquals("0:00", formatPlaybackTime(0L))
        assertEquals("0:59", formatPlaybackTime(59_999L))
        assertEquals("1:05", formatPlaybackTime(65_000L))
    }

    @Test
    fun formatTimeFromAnHour() {
        assertEquals("1:02:05", formatPlaybackTime(3_725_000L))
        assertEquals("1:00:00", formatPlaybackTime(3_600_000L))
    }

    @Test
    fun formatTimeNegativeIsZero() {
        assertEquals("0:00", formatPlaybackTime(-5L))
    }

    @Test
    fun progressIsFractionOfDuration() {
        val state = PlayerState(positionMs = 30_000L, durationMs = 120_000L)
        assertEquals(0.25f, state.progress, 0.0001f)
    }

    @Test
    fun progressIsZeroWhenDurationUnknownAndClampedAtOne() {
        assertEquals(0f, PlayerState(positionMs = 15_000L, durationMs = 0L).progress, 0.0001f)
        assertEquals(1f, PlayerState(positionMs = 150_000L, durationMs = 120_000L).progress, 0.0001f)
    }
}
