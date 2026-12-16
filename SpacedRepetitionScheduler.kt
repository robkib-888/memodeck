package com.memodeck.flashcards.domain

import com.memodeck.flashcards.data.db.CardEntity
import com.memodeck.flashcards.data.db.CardQueue
import com.memodeck.flashcards.model.Rating
import kotlin.math.max
import kotlin.math.roundToInt

/** SM-2 inspired scheduler with NEW / LEARNING / REVIEW / RELEARNING queues. */
object SpacedRepetitionScheduler {
    private const val MIN = 60_000L
    private const val DAY = 86_400_000L
    private const val MIN_EASE = 1.3f

    fun schedule(card: CardEntity, rating: Rating, now: Long): CardEntity {
        val reps = card.reps + 1
        return when (card.queue) {
            CardQueue.NEW, CardQueue.LEARNING, CardQueue.RELEARNING -> {
                val relearn = card.queue == CardQueue.RELEARNING
                val stay = if (relearn) CardQueue.RELEARNING else CardQueue.LEARNING
                when (rating) {
                    Rating.AGAIN -> card.copy(queue = stay, due = now + MIN, reps = reps)
                    Rating.HARD -> card.copy(queue = stay, due = now + 6 * MIN, reps = reps)
                    Rating.GOOD -> {
                        val ivl = if (relearn) max(1, card.interval) else 1
                        card.copy(queue = CardQueue.REVIEW, interval = ivl, due = now + ivl * DAY, reps = reps)
                    }
                    Rating.EASY -> {
                        val ivl = if (relearn) max(2, card.interval + 1) else 4
                        card.copy(queue = CardQueue.REVIEW, interval = ivl, due = now + ivl * DAY, reps = reps)
                    }
                }
            }
            CardQueue.REVIEW -> {
                val ivl = max(1, card.interval)
                when (rating) {
                    Rating.AGAIN -> card.copy(
                        queue = CardQueue.RELEARNING,
                        lapses = card.lapses + 1,
                        ease = max(MIN_EASE, card.ease - 0.2f),
                        interval = max(1, (ivl * 0.5f).roundToInt()),
                        due = now + 10 * MIN,
                        reps = reps
                    )
                    Rating.HARD -> {
                        val n = max(ivl + 1, (ivl * 1.2f).roundToInt())
                        card.copy(ease = max(MIN_EASE, card.ease - 0.15f), interval = n, due = now + n * DAY, reps = reps)
                    }
                    Rating.GOOD -> {
                        val n = max(ivl + 1, (ivl * card.ease).roundToInt())
                        card.copy(interval = n, due = now + n * DAY, reps = reps)
                    }
                    Rating.EASY -> {
                        val n = max(ivl + 1, (ivl * card.ease * 1.3f).roundToInt())
                        card.copy(ease = card.ease + 0.15f, interval = n, due = now + n * DAY, reps = reps)
                    }
                }
            }
        }
    }

    /** Short label such as "10m", "3h", "4d" for the next interval of a rating. */
    fun preview(card: CardEntity, rating: Rating, now: Long): String {
        val delta = schedule(card, rating, now).due - now
        val minutes = (delta / MIN).toInt().coerceAtLeast(1)
        return when {
            minutes < 60 -> "${minutes}m"
            minutes < 60 * 24 -> "${minutes / 60}h"
            else -> {
                val days = (delta / DAY.toDouble()).roundToInt().coerceAtLeast(1)
                if (days < 30) "${days}d" else String.format("%.1fmo", days / 30.0)
            }
        }
    }
}
