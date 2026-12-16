package com.memodeck.flashcards.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.memodeck.flashcards.data.db.DeckEntity
import com.memodeck.flashcards.util.AudioPlayerController
import com.memodeck.flashcards.util.CardContentFormatter
import java.io.File

@Composable
fun CardFace(
    html: String,
    textScale: Float,
    audio: AudioPlayerController,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val rendered = remember(html) { CardContentFormatter.render(html) }
    val dir = remember { CardContentFormatter.mediaDir(ctx) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (rendered.text.isNotEmpty()) {
            Text(
                text = rendered.text,
                fontSize = (18 * textScale).sp,
                lineHeight = (26 * textScale).sp
            )
        }
        rendered.images.forEach { name ->
            AsyncImage(
                model = File(dir, name),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                contentScale = ContentScale.Fit
            )
        }
        rendered.sounds.forEach { name ->
            OutlinedButton(onClick = { audio.play(File(dir, name)) }) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Play audio")
            }
        }
    }
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    confirm: String = "Save",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirm: String = "Confirm",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

fun flattenDecks(decks: List<DeckEntity>): List<Pair<DeckEntity, Int>> {
    val byParent = decks.groupBy { it.parentId }
    val out = ArrayList<Pair<DeckEntity, Int>>()
    fun walk(parent: Long?, depth: Int) {
        byParent[parent]?.sortedBy { it.name.lowercase() }?.forEach {
            out.add(it to depth)
            walk(it.id, depth + 1)
        }
    }
    walk(null, 0)
    return out
}
