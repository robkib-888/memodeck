@file:OptIn(ExperimentalMaterial3Api::class)

package com.memodeck.flashcards.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.memodeck.flashcards.data.db.CardEntity
import com.memodeck.flashcards.data.db.CardType
import com.memodeck.flashcards.data.db.DeckEntity
import com.memodeck.flashcards.domain.Stats
import com.memodeck.flashcards.model.Mode
import com.memodeck.flashcards.ui.CardFace
import com.memodeck.flashcards.ui.ConfirmDialog
import com.memodeck.flashcards.ui.MemoDeckViewModel
import com.memodeck.flashcards.ui.TextInputDialog
import com.memodeck.flashcards.ui.flattenDecks
import com.memodeck.flashcards.util.AudioPlayerController
import com.memodeck.flashcards.util.CardContentFormatter
import com.memodeck.flashcards.util.ClozeUtil
import com.memodeck.flashcards.util.TimeUtils

private sealed interface DeckDialog {
    object New : DeckDialog
    class Sub(val parent: DeckEntity) : DeckDialog
    class Rename(val deck: DeckEntity) : DeckDialog
    class Settings(val deck: DeckEntity) : DeckDialog
    class Delete(val deck: DeckEntity) : DeckDialog
}

private class CardEditorState(val card: CardEntity?)

@Composable
fun DecksScreen(vm: MemoDeckViewModel, onStudy: (Long?, String?) -> Unit) {
    var openDeck by rememberSaveable { mutableStateOf<Long?>(null) }
    val decks by vm.decks.collectAsStateWithLifecycle()
    val current = decks.firstOrNull { it.id == openDeck }
    if (current != null) {
        DeckDetail(vm, current, onBack = { openDeck = null }, onStudy = onStudy)
    } else {
        DeckList(vm, onOpen = { openDeck = it }, onStudy = onStudy)
    }
}

@Composable
private fun DeckList(vm: MemoDeckViewModel, onOpen: (Long) -> Unit, onStudy: (Long?, String?) -> Unit) {
    val decks by vm.decks.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val imp by vm.importState.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var dialog by remember { mutableStateOf<DeckDialog?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.importApkg(uri)
    }

    val byDeck = remember(cards) { cards.groupBy { it.deckId } }
    val flat = remember(decks) { flattenDecks(decks) }
    val q = query.trim().lowercase()
    val deckHits = remember(q, decks) {
        if (q.isEmpty()) emptyList() else decks.filter { it.name.lowercase().contains(q) }
    }
    val cardHits = remember(q, cards) {
        if (q.isEmpty()) emptyList() else cards.filter {
            it.front.lowercase().contains(q) || it.back.lowercase().contains(q) || it.tags.lowercase().contains(q)
        }.take(100)
    }
    val now = System.currentTimeMillis()
    val eod = TimeUtils.endOfDay(now)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Search decks, cards, tags") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !imp.running) {
                    Text("Import")
                }
            }
            if (imp.running) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                Text(imp.progress, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }
            imp.report?.let { report ->
                Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(report, Modifier.weight(1f))
                        TextButton(onClick = { vm.clearImportReport() }) { Text("OK") }
                    }
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (q.isEmpty()) {
                    if (flat.isEmpty()) {
                        item { Text("No decks yet. Tap + to create one, or import an Anki .apkg file.") }
                    }
                    items(flat, key = { it.first.id }) { (deck, depth) ->
                        val own = byDeck[deck.id].orEmpty()
                        DeckRow(
                            deck = deck,
                            depth = depth,
                            total = own.size,
                            due = own.count { Stats.isDue(it, now, eod) },
                            onOpen = { onOpen(deck.id) },
                            onStudy = { onStudy(deck.id, null) },
                            onSub = { dialog = DeckDialog.Sub(deck) },
                            onRename = { dialog = DeckDialog.Rename(deck) },
                            onDuplicate = { vm.duplicateDeck(deck.id) },
                            onSettings = { dialog = DeckDialog.Settings(deck) },
                            onDelete = { dialog = DeckDialog.Delete(deck) }
                        )
                    }
                } else {
                    if (deckHits.isEmpty() && cardHits.isEmpty()) item { Text("No matches.") }
                    if (deckHits.isNotEmpty()) item { Text("Decks", style = MaterialTheme.typography.titleSmall) }
                    items(deckHits, key = { "d${it.id}" }) { d ->
                        Card(onClick = { onOpen(d.id) }, modifier = Modifier.fillMaxWidth()) {
                            Text(d.name, Modifier.padding(16.dp))
                        }
                    }
                    if (cardHits.isNotEmpty()) item { Text("Cards", style = MaterialTheme.typography.titleSmall) }
                    items(cardHits, key = { "c${it.id}" }) { c ->
                        val deckName = decks.firstOrNull { it.id == c.deckId }?.name ?: ""
                        Card(onClick = { onOpen(c.deckId) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    CardContentFormatter.plain(c.front), maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    deckName + if (c.tags.isNotBlank()) " · ${c.tags}" else "",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { dialog = DeckDialog.New },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Icon(Icons.Filled.Add, contentDescription = "New deck") }
    }

    when (val d = dialog) {
        DeckDialog.New -> TextInputDialog("New deck", "", "Create", { dialog = null }) {
            vm.createDeck(it, null); dialog = null
        }
        is DeckDialog.Sub -> TextInputDialog("New subdeck in ${d.parent.name}", "", "Create", { dialog = null }) {
            vm.createDeck(it, d.parent.id); dialog = null
        }
        is DeckDialog.Rename -> TextInputDialog("Rename deck", d.deck.name, "Rename", { dialog = null }) {
            vm.renameDeck(d.deck, it); dialog = null
        }
        is DeckDialog.Settings -> DeckSettingsDialog(d.deck, { dialog = null }) {
            vm.updateDeck(it); dialog = null
        }
        is DeckDialog.Delete -> ConfirmDialog(
            "Delete deck?",
            "“${d.deck.name}”, its subdecks and all their cards will be deleted.",
            "Delete", { dialog = null }
        ) { vm.deleteDeck(d.deck.id); dialog = null }
        null -> Unit
    }
}

@Composable
private fun DeckRow(
    deck: DeckEntity, depth: Int, total: Int, due: Int,
    onOpen: () -> Unit, onStudy: () -> Unit, onSub: () -> Unit, onRename: () -> Unit,
    onDuplicate: () -> Unit, onSettings: () -> Unit, onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().padding(start = (depth * 16).dp)
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(deck.name, style = MaterialTheme.typography.titleMedium)
                Text("$total cards · $due due", style = MaterialTheme.typography.bodySmall)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Menu") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Study") }, onClick = { menu = false; onStudy() })
                    DropdownMenuItem(text = { Text("Add subdeck") }, onClick = { menu = false; onSub() })
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text("Study settings") }, onClick = { menu = false; onSettings() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun DeckSettingsDialog(deck: DeckEntity, onDismiss: () -> Unit, onSave: (DeckEntity) -> Unit) {
    var mode by remember { mutableStateOf(deck.modeOverride) }
    var newLimit by remember { mutableStateOf(deck.newLimit.toString()) }
    var reviewLimit by remember { mutableStateOf(deck.reviewLimit.toString()) }
    var sessionLimit by remember { mutableStateOf(deck.sessionLimit.toString()) }
    var shuffle by remember { mutableStateOf(deck.shuffle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Study settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mode override")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mode == null, onClick = { mode = null }, label = { Text("Default") })
                    FilterChip(selected = mode == Mode.SR, onClick = { mode = Mode.SR }, label = { Text("SR") })
                    FilterChip(selected = mode == Mode.NORMAL, onClick = { mode = Mode.NORMAL }, label = { Text("Normal") })
                }
                OutlinedTextField(newLimit, { newLimit = it.filter(Char::isDigit) }, label = { Text("New cards / day") }, singleLine = true)
                OutlinedTextField(reviewLimit, { reviewLimit = it.filter(Char::isDigit) }, label = { Text("Reviews / day") }, singleLine = true)
                OutlinedTextField(sessionLimit, { sessionLimit = it.filter(Char::isDigit) }, label = { Text("Session card limit (0 = none)") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Shuffle cards", Modifier.weight(1f))
                    Switch(checked = shuffle, onCheckedChange = { shuffle = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    deck.copy(
                        modeOverride = mode,
                        newLimit = newLimit.toIntOrNull() ?: 20,
                        reviewLimit = reviewLimit.toIntOrNull() ?: 200,
                        sessionLimit = sessionLimit.toIntOrNull() ?: 0,
                        shuffle = shuffle
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun DeckDetail(
    vm: MemoDeckViewModel, deck: DeckEntity, onBack: () -> Unit, onStudy: (Long?, String?) -> Unit
) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val mine = remember(cards, deck.id) { cards.filter { it.deckId == deck.id }.sortedBy { it.id } }
    var editor by remember { mutableStateOf<CardEditorState?>(null) }
    var toDelete by remember { mutableStateOf<CardEntity?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                Column(Modifier.weight(1f)) {
                    Text(deck.name, style = MaterialTheme.typography.titleLarge)
                    Text("${mine.size} cards", style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onStudy(deck.id, null) }) { Text("Study") }
                OutlinedButton(onClick = { onStudy(deck.id, Mode.NORMAL) }) { Text("Normal mode") }
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (mine.isEmpty()) item { Text("No cards in this deck yet. Tap + to add one.") }
                items(mine, key = { it.id }) { c ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(CardContentFormatter.plain(c.front), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    CardContentFormatter.plain(c.back), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(onClick = { editor = CardEditorState(c) }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit")
                            }
                            IconButton(onClick = { toDelete = c }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { editor = CardEditorState(null) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Icon(Icons.Filled.Add, contentDescription = "Add card") }
    }

    editor?.let { ed ->
        CardEditorDialog(
            initial = ed.card,
            textScale = prefs.textScale,
            audio = vm.audio,
            onDismiss = { editor = null },
            onSave = { type, front, back, tags, image ->
                vm.saveCard(deck.id, ed.card, type, front, back, tags, image)
                editor = null
            }
        )
    }
    toDelete?.let { c ->
        ConfirmDialog("Delete card?", "This card and its review history will be deleted.", "Delete", { toDelete = null }) {
            vm.deleteCard(c); toDelete = null
        }
    }
}

@Composable
private fun CardEditorDialog(
    initial: CardEntity?,
    textScale: Float,
    audio: AudioPlayerController,
    onDismiss: () -> Unit,
    onSave: (CardType, String, String, String, Uri?) -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: CardType.BASIC) }
    var front by remember { mutableStateOf(initial?.front ?: "") }
    var back by remember { mutableStateOf(initial?.back ?: "") }
    var tags by remember { mutableStateOf(initial?.tags ?: "") }
    var image by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) image = uri
    }
    val isNew = initial == null
    val isCloze = isNew && type == CardType.CLOZE

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New card" else "Edit card") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isNew) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CardType.values().forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t.name.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = front, onValueChange = { front = it }, minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (isCloze) "Text with {{c1::hidden}} parts" else "Front") }
                )
                OutlinedTextField(
                    value = back, onValueChange = { back = it }, minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (isCloze) "Extra (optional)" else "Back") }
                )
                OutlinedTextField(
                    value = tags, onValueChange = { tags = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), label = { Text("Tags") }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }) {
                        Text(if (image == null) "Attach image" else "Change image")
                    }
                    if (image != null) TextButton(onClick = { image = null }) { Text("Remove") }
                }
                image?.let {
                    AsyncImage(
                        model = it, contentDescription = null,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 120.dp)
                    )
                }
                HorizontalDivider()
                Text("Preview", style = MaterialTheme.typography.labelLarge)
                val n = if (isCloze) ClozeUtil.numbers(front).firstOrNull() else null
                val previewFront = if (n != null) ClozeUtil.render(front, n, true) else front
                val previewBack = if (n != null) {
                    ClozeUtil.render(front, n, false) + if (back.isBlank()) "" else "<br><br>$back"
                } else back
                CardFace(previewFront, textScale, audio)
                HorizontalDivider()
                CardFace(previewBack, textScale, audio)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (front.isNotBlank()) onSave(type, front.trim(), back.trim(), tags.trim(), image)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
