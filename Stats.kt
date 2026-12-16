package com.memodeck.flashcards.domain

import com.memodeck.flashcards.data.db.CardEntity
import com.memodeck.flashcards.data.db.CardQueue
import com.memodeck.flashcards.data.db.DeckEntity
import com.memodeck.flashcards.data.db.ReviewLogEntity
import com.memodeck.flashcards.model.Mode
import com.memodeck.flashcards.util.TimeUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DeckStat(val deck: DeckEntity, val total: Int, val due: Int)

data class StatsResult(
    val dueNow: Int,
    val newCount: Int,
    val learning: Int,
    val review: Int,
    val total: Int,
    val decks: Int,
    val reviewsToday: Int,
    val totalReviews: Int,
    val mature: Int,
    val retention: Int?,
    val streak: Int,
    val last7: List<Pair<String, Int>>,
    val perDeck: List<DeckStat>
)

object Stats {
    fun isDue(c: CardEntity, now: Long, endOfDay: Long): Boolean = when (c.queue) {
        CardQueue.NEW -> false
        CardQueue.LEARNING, CardQueue.RELEARNING -> c.due <= now + 20 * 60_000L
        CardQueue.REVIEW -> c.due <= endOfDay
    }

    fun compute(
        cards: List<CardEntity>,
        logs: List<ReviewLogEntity>,
        decks: List<DeckEntity>,
        now: Long = System.currentTimeMillis()
    ): StatsResult {
        val eod = TimeUtils.endOfDay(now)
        val today = TimeUtils.startOfDay(now)
        val perDay = logs.groupingBy { TimeUtils.startOfDay(it.timestamp) }.eachCount()

        val fmt = SimpleDateFormat("EEE", Locale.getDefault())
        val last7 = (6 downTo 0).map { i ->
            val day = TimeUtils.addDays(today, -i)
            fmt.format(Date(day)) to (perDay[day] ?: 0)
        }

        var day = if ((perDay[today] ?: 0) > 0) today else TimeUtils.addDays(today, -1)
        var streak = 0
        while ((perDay[day] ?: 0) > 0) {
            streak++
            day = TimeUtils.addDays(day, -1)
        }

        val srLogs = logs.filter { !it.wasNew && it.mode == Mode.SR }
        val retention = if (srLogs.isEmpty()) null else 100 * srLogs.count { it.rating >= 2 } / srLogs.size

        val byDeck = cards.groupBy { it.deckId }
        return StatsResult(
            dueNow = cards.count { isDue(it, now, eod) },
            newCount = cards.count { it.queue == CardQueue.NEW },
            learning = cards.count { it.queue == CardQueue.LEARNING || it.queue == CardQueue.RELEARNING },
            review = cards.count { it.queue == CardQueue.REVIEW },
            total = cards.size,
            decks = decks.size,
            reviewsToday = perDay[today] ?: 0,
            totalReviews = logs.size,
            mature = cards.count { it.interval >= 21 },
            retention = retention,
            streak = streak,
            last7 = last7,
            perDeck = decks.map { d ->
                val own = byDeck[d.id].orEmpty()
                DeckStat(d, own.size, own.count { isDue(it, now, eod) })
            }
        )
    }
}
