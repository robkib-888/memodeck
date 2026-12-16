package com.memodeck.flashcards.model

import com.memodeck.flashcards.data.db.CardEntity

object Mode {
    const val SR = "SR"
    const val NORMAL = "NORMAL"
}

enum class Rating(val label: String) {
    AGAIN("Again"), HARD("Hard"), GOOD("Good"), EASY("Easy")
}

data class Prefs(
    val theme: String = "SYSTEM",
    val srEnabled: Boolean = true,
    val defaultMode: String = Mode.SR,
    val newPerDay: Int = 20,
    val reviewPerDay: Int = 200,
    val textScale: Float = 1f,
    val animations: Boolean = true,
    val reminder: Boolean = false
)

data class Session(
    val deckId: Long?,
    val title: String,
    val mode: String,
    val queue: List<CardEntity>,
    val index: Int = 0,
    val revealed: Boolean = false,
    val known: Int = 0,
    val unknown: Int = 0
) {
    val finished: Boolean get() = index >= queue.size
    val current: CardEntity? get() = queue.getOrNull(index)
}

data class ImportUi(
    val running: Boolean = false,
    val progress: String = "",
    val report: String? = null
)
