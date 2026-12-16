@file:OptIn(ExperimentalMaterial3Api::class)

package com.memodeck.flashcards.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.memodeck.flashcards.domain.SpacedRepetitionScheduler
import com.memodeck.flashcards.model.Mode
import com.memodeck.flashcards.model.Rating
import com.memodeck.flashcards.ui.CardFace
import com.memodeck.flashcards.ui.MemoDeckViewModel
import kotlin.math.min

@Composable
fun StudyScreen(vm: MemoDeckViewModel) {
    val session by vm.session.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val s = session
    if (s == null) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "No study session yet. Press Start Studying on Home, or pick a deck on the Decks tab.",
                textAlign = TextAlign.Center
            )
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleMedium)
                Text("${min(s.index + 1, s.queue.size)} / ${s.queue.size}", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = s.mode == Mode.SR,
                enabled = prefs.srEnabled,
                onClick = { if (s.mode != Mode.SR) vm.startStudy(s.deckId, Mode.SR) },
                label = { Text("Spaced repetition") }
            )
            FilterChip(
                selected = s.mode == Mode.NORMAL,
                onClick = { if (s.mode != Mode.NORMAL) vm.startStudy(s.deckId, Mode.NORMAL) },
                label = { Text("Normal") }
            )
        }

        val card = s.current
        if (card == null) {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (s.queue.isEmpty()) {
                    Text("Nothing to study right now.", style = MaterialTheme.typography.titleLarge)
                    Text("No cards are due. Come back later or try Normal mode.", textAlign = TextAlign.Center)
                } else {
                    Text("Session complete", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (s.mode == Mode.NORMAL) "Known: ${s.known} · Unknown: ${s.unknown}"
                        else "${s.queue.size} cards reviewed"
                    )
                }
                Button(onClick = { vm.startStudy(s.deckId, s.mode) }, modifier = Modifier.padding(top = 16.dp)) {
                    Text("Restart session")
                }
            }
            return@Column
        }

        val anim = if (prefs.animations) Modifier.animateContentSize() else Modifier
        Card(Modifier.fillMaxWidth().weight(1f)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp).then(anim),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CardFace(card.front, prefs.textScale, vm.audio)
                if (s.revealed) {
                    HorizontalDivider()
                    CardFace(card.back, prefs.textScale, vm.audio)
                }
            }
        }

        if (s.mode == Mode.SR) {
            if (!s.revealed) {
                Button(onClick = { vm.reveal() }, modifier = Modifier.fillMaxWidth()) { Text("Show answer") }
            } else {
                val now = System.currentTimeMillis()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Rating.values().forEach { r ->
                        FilledTonalButton(
                            onClick = { vm.rate(r) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(r.label, fontSize = 13.sp, maxLines = 1)
                                Text(SpacedRepetitionScheduler.preview(card, r, now), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { vm.mark(false) }, enabled = s.revealed, modifier = Modifier.weight(1f)) {
                    Text("Unknown")
                }
                FilledTonalButton(onClick = { vm.mark(true) }, enabled = s.revealed, modifier = Modifier.weight(1f)) {
                    Text("Known")
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.previous() }, enabled = s.index > 0, modifier = Modifier.weight(1f)) {
                    Text("Previous")
                }
                Button(onClick = { vm.toggleReveal() }, modifier = Modifier.weight(1f)) {
                    Text(if (s.revealed) "Hide" else "Flip")
                }
                OutlinedButton(onClick = { vm.next() }, modifier = Modifier.weight(1f)) { Text("Next") }
            }
        }
    }
}
