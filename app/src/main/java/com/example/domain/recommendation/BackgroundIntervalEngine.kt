package com.example.domain.recommendation

import com.example.domain.model.ContextTimeSlot
import kotlin.math.max
import kotlin.random.Random

/**
 * Computes bounded adaptive intervals for background widget updates.
 * Respects Android WorkManager's 15-minute minimum periodic interval and never guarantees exact timing.
 */
object BackgroundIntervalEngine {
    const val MIN_WORKMANAGER_INTERVAL_MINUTES = 15L
    const val MAX_INTERVAL_MINUTES = 360L

    fun computeNextDelayMinutes(
        preferredBaseMinutes: Int,
        timeSlot: ContextTimeSlot,
        isRandomMode: Boolean,
        random: Random = Random.Default,
    ): Long {
        val base = max(MIN_WORKMANAGER_INTERVAL_MINUTES, preferredBaseMinutes.toLong())
            .coerceAtMost(MAX_INTERVAL_MINUTES)

        val multiplier = when {
            isRandomMode -> 0.65 + random.nextDouble() * 0.70 // +/- 35% bounded jitter
            timeSlot == ContextTimeSlot.NIGHT -> 1.25 // quieter at night
            else -> 0.85 + random.nextDouble() * 0.30
        }

        return (base * multiplier).toLong()
            .coerceIn(MIN_WORKMANAGER_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)
    }
}
