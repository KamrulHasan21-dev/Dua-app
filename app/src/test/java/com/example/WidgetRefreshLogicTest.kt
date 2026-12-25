package com.example

import com.example.data.local.prefs.WidgetConfig
import com.example.widget.WidgetUpdater
import com.example.worker.RotationScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRefreshLogicTest {

    @Test
    fun computeMinGapMs_preservesExistingContract() {
        assertEquals(14L * 60_000L, RotationScheduler.computeMinGapMs(15))
        assertEquals(19L * 60_000L, RotationScheduler.computeMinGapMs(20))
        assertEquals(59L * 60_000L, RotationScheduler.computeMinGapMs(60))
    }

    @Test
    fun computeWorkerMinGapMs_allowsLegitimateFlexWakeups() {
        // 15m periodic work with 5m WorkManager flex may fire at T+10m
        val gap15 = RotationScheduler.computeWorkerMinGapMs(15)
        assertTrue("Expected T+10m to pass gap for 15m interval, gap=$gap15", 10L * 60_000L >= gap15)
        assertFalse("Expected T+5m to be skipped for 15m interval, gap=$gap15", 5L * 60_000L >= gap15)

        // 20m periodic work with 5m WorkManager flex may fire at T+15m
        val gap20 = RotationScheduler.computeWorkerMinGapMs(20)
        assertTrue("Expected T+15m to pass gap for 20m interval, gap=$gap20", 15L * 60_000L >= gap20)
        assertFalse("Expected T+10m to be skipped for 20m interval, gap=$gap20", 10L * 60_000L >= gap20)

        // 60m periodic work with 5m WorkManager flex may fire at T+55m
        val gap60 = RotationScheduler.computeWorkerMinGapMs(60)
        assertTrue("Expected T+55m to pass gap for 60m interval, gap=$gap60", 55L * 60_000L >= gap60)
        assertFalse("Expected T+45m to be skipped for 60m interval, gap=$gap60", 45L * 60_000L >= gap60)
    }

    @Test
    fun computeRenderFingerprint_changesWhenManualLockChanges() {
        val config = WidgetConfig()
        val unlocked = WidgetUpdater.computeRenderFingerprint(
            dua = null,
            config = config,
            latestReaction = null,
            playingDuaId = null,
            useAiVoiceFallback = true,
            nextRotationBucketMinute = 100L,
            isManualLocked = false,
        )
        val locked = WidgetUpdater.computeRenderFingerprint(
            dua = null,
            config = config,
            latestReaction = null,
            playingDuaId = null,
            useAiVoiceFallback = true,
            nextRotationBucketMinute = 100L,
            isManualLocked = true,
        )
        assertNotEquals(unlocked, locked)
        assertFalse(WidgetUpdater.shouldSkipUpdate(unlocked, locked))
    }
}
