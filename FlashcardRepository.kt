package com.memodeck.flashcards.data.repository

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.room.withTransaction
import com.memodeck.flashcards.data.db.CardEntity
import com.memodeck.flashcards.data.db.CardQueue
import com.memodeck.flashcards.data.db.CardType
import com.memodeck.flashcards.data.db.DeckEntity
import com.memodeck.flashcards.data.db.MemoDeckDatabase
import com.memodeck.flashcards.data.db.ReviewLogEntity
import com.memodeck.flashcards.domain.SpacedRepetitionScheduler
import com.memodeck.flashcards.model.Mode
import com.memodeck.flashcards.model.Rating
import com.memodeck.flashcards.util.CardContentFormatter
import com.memodeck.flashcards.util.ClozeUtil
import com.memodeck.flashcards.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max

class FlashcardRepository(val context: Context, val db: MemoDeckDatabase) {
    private val deckDao = db.deckDao()
    private val cardDao = db.cardDao()
    private val logDao = db.reviewDao()

    fun observeDecks() = deckDao.observeAll()
    fun observeCards() = cardDao.observeAll()
    fun observeLogs() = logDao.observeAll()

    suspend fun getDeck(id: Long): DeckEntity? = deckDao.get(id)

    // ---------- decks ----------
    suspend fun createDeck(name: String, parentId: Long?): Long =
        deckDao.insert(DeckEntity(name = name.trim(), parentId = parentId))

    suspend fun updateDeck(deck: DeckEntity) = deckDao.update(deck)

    suspend fun descendantIds(id: Long): List<Long> {
        val all = deckDao.getAll()
        val out = mutableListOf(id)
        var i = 0
        while (i < out.size) {
            val cur = out[i++]
            all.filter { it.parentId == cur }.forEach { out.add(it.id) }
        }
        return out
    }

    suspend fun deleteDeck(id: Long) {
        db.withTransaction {
            descendantIds(id).reversed().forEach { deckDao.deleteById(it) }
        }
    }

    suspend fun duplicateDeck(id: Long) {
        db.withTransaction {
            val all = deckDao.getAll()
            val src = all.first { it.id == id }
            suspend fun copyDeck(d: DeckEntity, newParent: Long?, rename: Boolean) {
                val newId = deckDao.insert(
                    d.copy(id = 0, parentId = newParent, name = if (rename) d.name + " (copy)" else d.name)
                )
                val copies = cardDao.inDecks(listOf(d.id)).map {
                    it.copy(
                        id = 0, deckId = newId, queue = CardQueue.NEW, due = 0, interval = 0,
                        ease = 2.5f, reps = 0, lapses = 0, known = 0
                    )
                }
                cardDao.insertAll(copies)
                all.filter { it.parentId == d.id }.forEach { copyDeck(it, newId, false) }
            }
            copyDeck(src, src.parentId, true)
        }
    }

    /** Creates every level of an "A::B::C" path that is missing and returns the leaf id. */
    suspend fun ensureDeckPath(path: String, template: DeckEntity? = null): Long {
        val parts = path.split("::").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("Default") }
        var parent: Long? = null
        parts.forEachIndexed { i, name ->
            val existing = deckDao.find(name, parent)
            parent = existing?.id ?: deckDao.insert(
                if (i == parts.lastIndex && template != null) template.copy(id = 0, name = name, parentId = parent)
                else DeckEntity(name = name, parentId = parent)
            )
        }
        return parent!!
    }

    // ---------- cards ----------
    suspend fun addCards(deckId: Long, type: CardType, front: String, back: String, tags: String): Int {
        val guid = UUID.randomUUID().toString()
        fun make(f: String, b: String, ord: Int, t: CardType) =
            CardEntity(deckId = deckId, noteGuid = guid, ord = ord, type = t, front = f, back = b, tags = tags)

        val cards: List<CardEntity> = when (type) {
            CardType.BASIC -> listOf(make(front, back, 0, CardType.BASIC))
            CardType.REVERSED -> listOf(
                make(front, back, 0, CardType.REVERSED),
                make(back, front, 1, CardType.REVERSED)
            )
            CardType.CLOZE -> ClozeUtil.numbers(front).map { n ->
                val extra = if (back.isBlank()) "" else "<br><br>$back"
                make(
                    ClozeUtil.render(front, n, true),
                    ClozeUtil.render(front, n, false) + extra,
                    n - 1,
                    CardType.CLOZE
                )
            }
        }
        if (cards.isEmpty()) return 0
        return cardDao.insertAll(cards).count { it > 0 }
    }

    suspend fun insertCards(list: List<CardEntity>): Int =
        list.chunked(500).sumOf { chunk -> cardDao.insertAll(chunk).count { it > 0 } }

    suspend fun updateCard(card: CardEntity) = cardDao.update(card)
    suspend fun deleteCard(card: CardEntity) = cardDao.delete(card)
    suspend fun setKnown(card: CardEntity, value: Int) = cardDao.update(card.copy(known = value))

    suspend fun copyImage(uri: Uri): String = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(cr.getType(uri)) ?: "jpg"
        val name = "img_${System.currentTimeMillis()}.$ext"
        val dir = CardContentFormatter.mediaDir(context)
        dir.mkdirs()
        cr.openInputStream(uri)?.use { input ->
            File(dir, name).outputStream().use { out -> input.copyTo(out) }
        } ?: throw IOException("Cannot read image")
        name
    }

    // ---------- studying ----------
    suspend fun buildQueue(
        deckId: Long?, mode: String, newLimit: Int, reviewLimit: Int, shuffle: Boolean, sessionLimit: Int
    ): List<CardEntity> {
        val cards = if (deckId == null) cardDao.all() else cardDao.inDecks(descendantIds(deckId))
        val now = System.currentTimeMillis()
        var list: List<CardEntity> = if (mode == Mode.SR) {
            val today = logDao.since(TimeUtils.startOfDay(now))
            val newDone = today.count { it.wasNew }
            val revDone = today.count { !it.wasNew }
            val learning = cards
                .filter { (it.queue == CardQueue.LEARNING || it.queue == CardQueue.RELEARNING) && it.due <= now + 20 * 60_000L }
                .sortedBy { it.due }
            val eod = TimeUtils.endOfDay(now)
            val review = cards.filter { it.queue == CardQueue.REVIEW && it.due <= eod }
                .sortedBy { it.due }.take(max(0, reviewLimit - revDone))
            val fresh = cards.filter { it.queue == CardQueue.NEW }
                .sortedBy { it.id }.take(max(0, newLimit - newDone))
            learning + review + fresh
        } else {
            cards.sortedBy { it.id }
        }
        if (shuffle) list = list.shuffled()
        if (sessionLimit > 0) list = list.take(sessionLimit)
        return list
    }

    suspend fun review(card: CardEntity, rating: Rating): CardEntity {
        val now = System.currentTimeMillis()
        val updated = SpacedRepetitionScheduler.schedule(card, rating, now)
        cardDao.update(updated)
        logDao.insert(
            ReviewLogEntity(
                cardId = card.id,
                timestamp = now,
                rating = rating.ordinal + 1,
                intervalAfter = updated.interval,
                wasNew = card.queue == CardQueue.NEW,
                mode = Mode.SR
            )
        )
        return updated
    }

    // ---------- backup / restore ----------
    suspend fun exportJson(): String {
        val decks = deckDao.getAll()
        val byId = decks.associateBy { it.id }
        fun pathOf(d: DeckEntity): String {
            val parts = ArrayDeque<String>()
            var cur: DeckEntity? = d
            while (cur != null) {
                parts.addFirst(cur.name)
                cur = cur.parentId?.let { byId[it] }
            }
            return parts.joinToString("::")
        }
        val deckArr = JSONArray()
        decks.forEach { d ->
            deckArr.put(
                JSONObject()
                    .put("path", pathOf(d))
                    .put("mode", d.modeOverride ?: JSONObject.NULL)
                    .put("newLimit", d.newLimit)
                    .put("reviewLimit", d.reviewLimit)
                    .put("shuffle", d.shuffle)
                    .put("sessionLimit", d.sessionLimit)
            )
        }
        val cardArr = JSONArray()
        cardDao.all().forEach { c ->
            val deck = byId[c.deckId] ?: return@forEach
            cardArr.put(
                JSONObject()
                    .put("deck", pathOf(deck))
                    .put("guid", c.noteGuid)
                    .put("ord", c.ord)
                    .put("type", c.type.name)
                    .put("front", c.front)
                    .put("back", c.back)
                    .put("tags", c.tags)
                    .put("queue", c.queue.name)
                    .put("due", c.due)
                    .put("interval", c.interval)
                    .put("ease", c.ease.toDouble())
                    .put("reps", c.reps)
                    .put("lapses", c.lapses)
                    .put("known", c.known)
                    .put("createdAt", c.createdAt)
            )
        }
        return JSONObject().put("version", 1).put("decks", deckArr).put("cards", cardArr).toString()
    }

    suspend fun importJson(text: String, replace: Boolean): Int = db.withTransaction {
        val root = JSONObject(text)
        if (replace) {
            cardDao.clear()
            deckDao.clear()
            logDao.clear()
        }
        val cache = HashMap<String, Long>()
        val decks = root.getJSONArray("decks")
        for (i in 0 until decks.length()) {
            val o = decks.getJSONObject(i)
            val path = o.getString("path")
            val template = DeckEntity(
                name = "",
                modeOverride = if (o.isNull("mode")) null else o.optString("mode"),
                newLimit = o.optInt("newLimit", 20),
                reviewLimit = o.optInt("reviewLimit", 200),
                shuffle = o.optBoolean("shuffle", false),
                sessionLimit = o.optInt("sessionLimit", 0)
            )
            cache[path] = ensureDeckPath(path, template)
        }
        val arr = root.getJSONArray("cards")
        val list = ArrayList<CardEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val path = o.getString("deck")
            val deckId = cache.getOrPut(path) { ensureDeckPath(path) }
            list.add(
                CardEntity(
                    deckId = deckId,
                    noteGuid = o.getString("guid"),
                    ord = o.optInt("ord", 0),
                    type = CardType.valueOf(o.optString("type", "BASIC")),
                    front = o.getString("front"),
                    back = o.getString("back"),
                    tags = o.optString("tags", ""),
                    queue = CardQueue.valueOf(o.optString("queue", "NEW")),
                    due = o.optLong("due", 0),
                    interval = o.optInt("interval", 0),
                    ease = o.optDouble("ease", 2.5).toFloat(),
                    reps = o.optInt("reps", 0),
                    lapses = o.optInt("lapses", 0),
                    known = o.optInt("known", 0),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }
        insertCards(list)
    }

    suspend fun eraseAll() {
        db.withTransaction {
            logDao.clear()
            cardDao.clear()
            deckDao.clear()
        }
        withContext(Dispatchers.IO) { CardContentFormatter.mediaDir(context).deleteRecursively() }
    }
}
