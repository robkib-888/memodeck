package com.memodeck.flashcards.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.memodeck.flashcards.data.apkg.ApkgImporter
import com.memodeck.flashcards.data.db.CardEntity
import com.memodeck.flashcards.data.db.CardQueue
import com.memodeck.flashcards.data.db.CardType
import com.memodeck.flashcards.data.db.DeckEntity
import com.memodeck.flashcards.data.db.MemoDeckDatabase
import com.memodeck.flashcards.data.prefs.PreferencesManager
import com.memodeck.flashcards.data.repository.FlashcardRepository
import com.memodeck.flashcards.model.ImportUi
import com.memodeck.flashcards.model.Mode
import com.memodeck.flashcards.model.Prefs
import com.memodeck.flashcards.model.Rating
import com.memodeck.flashcards.model.Session
import com.memodeck.flashcards.util.AudioPlayerController
import com.memodeck.flashcards.worker.StudyReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class MemoDeckViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = FlashcardRepository(app, MemoDeckDatabase.get(app))
    private val prefsManager = PreferencesManager(app)
    val audio = AudioPlayerController()

    val decks = repo.observeDecks().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val cards = repo.observeCards().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val logs = repo.observeLogs().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val prefs = prefsManager.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Prefs())

    val message = MutableStateFlow<String?>(null)
    val importState = MutableStateFlow(ImportUi())
    val session = MutableStateFlow<Session?>(null)
    private var busy = false

    fun clearMessage() { message.value = null }
    fun postMessage(text: String) { message.value = text }
    fun clearImportReport() { importState.value = importState.value.copy(report = null) }

    // ---------- study ----------
    fun startStudy(deckId: Long?, forcedMode: String? = null) {
        viewModelScope.launch {
            val p = prefs.value
            val deck = deckId?.let { repo.getDeck(it) }
            var mode = forcedMode ?: deck?.modeOverride ?: p.defaultMode
            if (!p.srEnabled) mode = Mode.NORMAL
            val queue = repo.buildQueue(
                deckId, mode,
                deck?.newLimit ?: p.newPerDay,
                deck?.reviewLimit ?: p.reviewPerDay,
                deck?.shuffle ?: false,
                deck?.sessionLimit ?: 0
            )
            session.value = Session(deckId, deck?.name ?: "All decks", mode, queue)
        }
    }

    fun reveal() { session.value = session.value?.copy(revealed = true) }
    fun toggleReveal() { session.value = session.value?.let { it.copy(revealed = !it.revealed) } }

    fun rate(r: Rating) {
        val s = session.value ?: return
        val c = s.current ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val u = repo.review(c, r)
                val now = System.currentTimeMillis()
                val relearn = u.queue == CardQueue.LEARNING || u.queue == CardQueue.RELEARNING
                val q = if (relearn && u.due <= now + 20 * 60_000L) s.queue + u else s.queue
                session.value = s.copy(queue = q, index = s.index + 1, revealed = false)
            } finally {
                busy = false
            }
        }
    }

    fun mark(known: Boolean) {
        val s = session.value ?: return
        val c = s.current ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                repo.setKnown(c, if (known) 1 else -1)
                session.value = s.copy(
                    index = s.index + 1,
                    revealed = false,
                    known = s.known + if (known) 1 else 0,
                    unknown = s.unknown + if (known) 0 else 1
                )
            } finally {
                busy = false
            }
        }
    }

    fun next() {
        val s = session.value ?: return
        if (s.index < s.queue.size) session.value = s.copy(index = s.index + 1, revealed = false)
    }

    fun previous() {
        val s = session.value ?: return
        if (s.index > 0) session.value = s.copy(index = s.index - 1, revealed = false)
    }

    // ---------- decks ----------
    fun createDeck(name: String, parentId: Long?) = viewModelScope.launch { repo.createDeck(name, parentId) }
    fun renameDeck(deck: DeckEntity, name: String) = viewModelScope.launch { repo.updateDeck(deck.copy(name = name)) }
    fun updateDeck(deck: DeckEntity) = viewModelScope.launch { repo.updateDeck(deck) }
    fun duplicateDeck(id: Long) = viewModelScope.launch { repo.duplicateDeck(id) }
    fun deleteDeck(id: Long) = viewModelScope.launch { repo.deleteDeck(id) }

    // ---------- cards ----------
    fun saveCard(
        deckId: Long, existing: CardEntity?, type: CardType,
        front: String, back: String, tags: String, image: Uri?
    ) {
        viewModelScope.launch {
            try {
                var f = front
                if (image != null) {
                    val name = repo.copyImage(image)
                    f += "<br><img src=\"$name\">"
                }
                if (existing != null) {
                    repo.updateCard(existing.copy(front = f, back = back, tags = tags))
                    message.value = "Card updated"
                } else {
                    val n = repo.addCards(deckId, type, f, back, tags)
                    message.value = if (n == 0) "Cloze cards need text like {{c1::answer}}" else "Added $n card(s)"
                }
            } catch (e: Exception) {
                message.value = "Could not save card: ${e.message}"
            }
        }
    }

    fun deleteCard(card: CardEntity) = viewModelScope.launch { repo.deleteCard(card) }

    // ---------- import / backup ----------
    fun importApkg(uri: Uri) {
        if (importState.value.running) return
        viewModelScope.launch {
            importState.value = ImportUi(running = true, progress = "Starting…")
            try {
                val r = ApkgImporter(getApplication(), repo).import(uri) {
                    importState.value = ImportUi(running = true, progress = it)
                }
                importState.value = ImportUi(
                    report = "Imported ${r.cards} cards into ${r.decks} deck(s). " +
                        "${r.skipped} duplicates skipped, ${r.media} media files."
                )
            } catch (e: Exception) {
                importState.value = ImportUi(report = "Import failed: ${e.message}")
            }
        }
    }

    fun backupTo(uri: Uri) {
        viewModelScope.launch {
            try {
                val json = repo.exportJson()
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "w")
                        ?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: error("Cannot write file")
                }
                message.value = "Backup saved"
            } catch (e: Exception) {
                message.value = "Backup failed: ${e.message}"
            }
        }
    }

    fun restoreFrom(uri: Uri, replace: Boolean) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: error("Cannot read file")
                }
                val n = repo.importJson(text, replace)
                session.value = null
                message.value = "Restored $n card(s)"
            } catch (e: Exception) {
                message.value = "Restore failed: ${e.message}"
            }
        }
    }

    fun eraseAll() {
        viewModelScope.launch {
            repo.eraseAll()
            session.value = null
            message.value = "All data erased"
        }
    }

    // ---------- settings ----------
    fun setTheme(v: String) = viewModelScope.launch { prefsManager.setTheme(v) }
    fun setSrEnabled(v: Boolean) = viewModelScope.launch { prefsManager.setSrEnabled(v) }
    fun setDefaultMode(v: String) = viewModelScope.launch { prefsManager.setDefaultMode(v) }
    fun setNewPerDay(v: Int) = viewModelScope.launch { prefsManager.setNewPerDay(v) }
    fun setReviewPerDay(v: Int) = viewModelScope.launch { prefsManager.setReviewPerDay(v) }
    fun setTextScale(v: Float) = viewModelScope.launch { prefsManager.setTextScale(v) }
    fun setAnimations(v: Boolean) = viewModelScope.launch { prefsManager.setAnimations(v) }

    fun setReminder(on: Boolean) {
        viewModelScope.launch {
            prefsManager.setReminder(on)
            val wm = WorkManager.getInstance(getApplication<Application>())
            if (on) {
                wm.enqueueUniquePeriodicWork(
                    "study_reminder",
                    ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<StudyReminderWorker>(24, TimeUnit.HOURS).build()
                )
            } else {
                wm.cancelUniqueWork("study_reminder")
            }
        }
    }

    override fun onCleared() {
        audio.release()
        super.onCleared()
    }
}
