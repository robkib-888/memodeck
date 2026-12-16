@file:OptIn(ExperimentalMaterial3Api::class)

package com.memodeck.flashcards.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.memodeck.flashcards.domain.Stats
import com.memodeck.flashcards.ui.MemoDeckViewModel
import com.memodeck.flashcards.ui.StatTile

@Composable
fun StatisticsScreen(vm: MemoDeckViewModel) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val decks by vm.decks.collectAsStateWithLifecycle()
    val st = remember(cards, logs, decks) { Stats.compute(cards, logs, decks) }
    val maxDay = (st.last7.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Statistics", style = MaterialTheme.typography.headlineMedium) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Total reviews", st.totalReviews.toString(), Modifier.weight(1f))
                StatTile("Mature (21d+)", st.mature.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("SR retention", st.retention?.let { "$it%" } ?: "–", Modifier.weight(1f))
                StatTile("Streak (days)", st.streak.toString(), Modifier.weight(1f))
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Reviews, last 7 days", style = MaterialTheme.typography.titleMedium)
                    Row(
                        Modifier.fillMaxWidth().height(140.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        st.last7.forEach { (label, n) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$n", fontSize = 11.sp)
                                Box(
                                    Modifier.width(24.dp)
                                        .height((90f * n / maxDay).dp.coerceAtLeast(2.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Text(label, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
        item { Text("Per deck", style = MaterialTheme.typography.titleMedium) }
        items(st.perDeck, key = { it.deck.id }) { d ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.deck.name, Modifier.weight(1f))
                    Text("${d.total} cards · ${d.due} due", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
