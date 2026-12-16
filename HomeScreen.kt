@file:OptIn(ExperimentalMaterial3Api::class)

package com.memodeck.flashcards.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.memodeck.flashcards.domain.Stats
import com.memodeck.flashcards.model.Mode
import com.memodeck.flashcards.ui.MemoDeckViewModel
import com.memodeck.flashcards.ui.StatTile

@Composable
fun HomeScreen(vm: MemoDeckViewModel, onStudy: (Long?, String?) -> Unit) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val decks by vm.decks.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val st = remember(cards, logs, decks) { Stats.compute(cards, logs, decks) }
    val goal = st.reviewsToday + st.dueNow
    val progress = if (goal == 0) 0f else st.reviewsToday.toFloat() / goal
    val recent = remember(decks) { decks.sortedByDescending { it.id }.take(3) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("MemoDeck", style = MaterialTheme.typography.headlineMedium) }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Today's progress", style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text("${st.reviewsToday} reviewed · ${st.dueNow} still due")
                    Text("Study streak: ${st.streak} day(s)")
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onStudy(null, null) }, modifier = Modifier.weight(1f)) {
                    Text(if (prefs.srEnabled) "Start Studying" else "Start (Normal)")
                }
                OutlinedButton(onClick = { onStudy(null, Mode.NORMAL) }, modifier = Modifier.weight(1f)) {
                    Text("Normal Mode")
                }
            }
        }
        val tiles = listOf(
            "Due" to st.dueNow, "New" to st.newCount, "Learning" to st.learning,
            "Review" to st.review, "Cards" to st.total, "Decks" to st.decks
        )
        tiles.chunked(3).forEach { rowTiles ->
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowTiles.forEach { (label, value) ->
                        StatTile(label, value.toString(), Modifier.weight(1f))
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { Text("Recent decks", style = MaterialTheme.typography.titleMedium) }
            items(recent, key = { it.id }) { d ->
                Card(onClick = { onStudy(d.id, null) }, modifier = Modifier.fillMaxWidth()) {
                    Text(d.name, Modifier.padding(16.dp))
                }
            }
        }
    }
}
