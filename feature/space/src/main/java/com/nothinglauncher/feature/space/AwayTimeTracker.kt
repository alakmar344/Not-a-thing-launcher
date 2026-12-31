package com.nothinglauncher.feature.space

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

/**
 * Nothing OS 5 **Away Time** tracker (`UsageEvents` screen-free break intervals).
 *
 * Pure JVM-testable interval math handles **midnight rollovers** and **DST spring-forward /
 * fall-back** transitions accurately by slicing raw UTC epoch intervals against `ZoneId` local
 * day bounds (`atStartOfDay(zone)`).
 */
object AwayTimeTracker {

    /** Minimum break length counted as an intentional screen-free streak (2 minutes). */
    const val MIN_BREAK_MS = 2 * 60_000L

    /** Ignore unplausibly huge overnight gaps when aggregating active awake streaks? No — cap per day at 24h! */
    const val SCREEN_INTERACTIVE = 15 // UsageEvents.Event.SCREEN_INTERACTIVE
    const val SCREEN_NON_INTERACTIVE = 16 // UsageEvents.Event.SCREEN_NON_INTERACTIVE

    data class ScreenTransition(val timestampMs: Long, val interactive: Boolean)

    data class AwaySession(
        val startMs: Long,
        val endMs: Long,
        val durationMs: Long,
    )

    data class DaySummary(
        val dateIso: String,
        val totalAwayMs: Long,
        val longestBreakMs: Long,
        val breakCount: Int,
    )

    /**
     * Slices screen-off → screen-on intervals cleanly into [targetDate] inside [zone] so DST
     * 23-hour and 25-hour days and midnight boundaries never double-count or produce negative durations.
     */
    fun computeDaySummary(
        transitions: List<ScreenTransition>,
        targetDate: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
        minBreakMs: Long = MIN_BREAK_MS,
        clipEndMs: Long? = null,
    ): DaySummary {
        val dayStartMs = targetDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val rawDayEndMs = targetDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val effectiveEndMs = if (clipEndMs != null) minOf(rawDayEndMs, clipEndMs) else rawDayEndMs
        val maxDayDuration = (rawDayEndMs - dayStartMs).coerceAtLeast(0L)

        val sorted = transitions.sortedBy { it.timestampMs }
        var offStart: Long? = null
        var total = 0L
        var longest = 0L
        var count = 0

        fun recordInterval(rawStart: Long, rawEnd: Long) {
            if (rawEnd <= rawStart) return
            val s = max(rawStart, dayStartMs)
            val e = minOf(rawEnd, effectiveEndMs)
            val dur = e - s
            if (dur >= minBreakMs) {
                total += dur
                if (dur > longest) longest = dur
                count++
            }
        }

        for (ev in sorted) {
            if (!ev.interactive) {
                if (offStart == null) offStart = ev.timestampMs
            } else {
                val start = offStart
                if (start != null) {
                    recordInterval(start, ev.timestampMs)
                    offStart = null
                }
            }
        }
        // Close dangling screen-off interval cleanly at effectiveEndMs (never into the future for today).
        val danglingStart = offStart
        if (danglingStart != null && danglingStart < effectiveEndMs) {
            recordInterval(danglingStart, effectiveEndMs)
        }

        return DaySummary(
            dateIso = targetDate.toString(),
            totalAwayMs = total.coerceAtMost(maxDayDuration),
            longestBreakMs = longest.coerceAtMost(maxDayDuration),
            breakCount = count,
        )
    }

    /** Queries the past 7 local days via `UsageEvents` (requires optional Usage Access). */
    fun loadLast7Days(context: Context, zone: ZoneId = ZoneId.systemDefault()): List<DaySummary> {
        val today = LocalDate.now(zone)
        val rangeStart = today.minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
        val nowMs = Instant.now().toEpochMilli()
        val events = mutableListOf<ScreenTransition>()
        try {
            val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
            val ue = usm.queryEvents(rangeStart, nowMs) ?: return emptyList()
            val ev = UsageEvents.Event()
            while (ue.hasNextEvent()) {
                ue.getNextEvent(ev)
                if (ev.eventType == SCREEN_INTERACTIVE) {
                    events += ScreenTransition(ev.timeStamp, interactive = true)
                } else if (ev.eventType == SCREEN_NON_INTERACTIVE) {
                    events += ScreenTransition(ev.timeStamp, interactive = false)
                }
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        val sorted = events.sortedBy { it.timestampMs }
        return (6 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            computeDaySummary(
                transitions = sorted,
                targetDate = date,
                zone = zone,
                clipEndMs = if (back == 0) nowMs else null,
            )
        }
    }
}
