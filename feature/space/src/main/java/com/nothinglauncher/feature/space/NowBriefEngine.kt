package com.nothinglauncher.feature.space

import java.time.LocalTime

/**
 * Local, 100% offline **Now Brief** daily deck engine (inspired by One UI 9 Now Brief, zero cloud AI,
 * zero telemetry, zero paywall). Composes calm contextual lines from local repositories only.
 */
object NowBriefEngine {

    data class BriefInput(
        val localTime: LocalTime,
        val nextEventTitle: String? = null,
        val nextEventWhen: String? = null,
        val weatherTempC: Int? = null,
        val weatherCondition: String? = null,
        val rainChancePct: Int? = null,
        val priorityDigestCount: Int = 0,
        val activeFocusTimerMinutesLeft: Int = 0,
        val awayStreakMinutes: Int = 0,
        val dailyIntention: String? = null,
        val checklistDone: Int = 0,
        val checklistTotal: Int = 0,
    )

    data class BriefCardItem(
        val badge: String,
        val title: String,
        val detail: String,
    )

    data class NowBriefDeck(
        val greeting: String,
        val headline: String,
        val items: List<BriefCardItem>,
    )

    fun compose(input: BriefInput, maxItems: Int = 6): NowBriefDeck {
        val greeting = when (input.localTime.hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Wind down"
        }
        val items = mutableListOf<BriefCardItem>()
        if (!input.nextEventTitle.isNullOrBlank()) {
            items += BriefCardItem(
                badge = "NEXT",
                title = input.nextEventTitle.trim(),
                detail = input.nextEventWhen?.trim().orEmpty().ifEmpty { "Today" },
            )
        }
        if (input.weatherTempC != null) {
            val rainNote = if ((input.rainChancePct ?: 0) >= 35) " · ${input.rainChancePct}% rain" else ""
            val cond = input.weatherCondition?.takeIf { it.isNotBlank() } ?: "Local"
            items += BriefCardItem(
                badge = "WEATHER",
                title = "${input.weatherTempC}° · $cond",
                detail = "Offline cache$rainNote",
            )
        }
        if (input.activeFocusTimerMinutesLeft > 0) {
            items += BriefCardItem(
                badge = "FOCUS",
                title = "${input.activeFocusTimerMinutesLeft}m left in focus block",
                detail = input.dailyIntention?.takeIf { it.isNotBlank() } ?: "Keep going",
            )
        }
        if (input.awayStreakMinutes >= 10) {
            val h = input.awayStreakMinutes / 60
            val m = input.awayStreakMinutes % 60
            val label = if (h > 0) "${h}h ${m}m" else "${m}m"
            items += BriefCardItem(
                badge = "AWAY",
                title = "$label screen-free today",
                detail = "Calm streak",
            )
        }
        if (input.priorityDigestCount > 0) {
            items += BriefCardItem(
                badge = "DIGEST",
                title = "${input.priorityDigestCount} priority alert${if (input.priorityDigestCount == 1) "" else "s"}",
                detail = "Batched silently",
            )
        }
        if (input.checklistTotal > 0) {
            items += BriefCardItem(
                badge = "LIST",
                title = "${input.checklistDone}/${input.checklistTotal} done",
                detail = "Essential checklist",
            )
        }
        val headline = when {
            !input.dailyIntention.isNullOrBlank() -> input.dailyIntention.trim()
            items.isEmpty() -> "Nothing urgent. Enjoy the quiet."
            else -> items.first().title
        }
        return NowBriefDeck(greeting = greeting, headline = headline, items = items.take(maxItems.coerceAtLeast(1)))
    }
}
