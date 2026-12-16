@file:OptIn(ExperimentalMaterial3Api::class)

package com.memodeck.flashcards.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.memodeck.flashcards.model.Mode
import com.memodeck.flashcards.ui.ConfirmDialog
import com.memodeck.flashcards.ui.MemoDeckViewModel
import kotlin.math.roundToInt

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, text: (Float) -> String,
    onCommit: (Float) -> Unit
) {
    var local by remember(value) { mutableStateOf(value) }
    Text("$label: ${text(local)}")
    Slider(value = local, onValueChange = { local = it }, valueRange = range, onValueChangeFinished = { onCommit(local) })
}

@Composable
fun SettingsScreen(vm: MemoDeckViewModel) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var confirmErase by remember { mutableStateOf(false) }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? -> if (uri != null) vm.backupTo(uri) }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> if (uri != null) restoreUri = uri }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.setReminder(true) else vm.postMessage("Notification permission was denied")
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        Section("Appearance") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("SYSTEM", "LIGHT", "DARK").forEach { t ->
                    FilterChip(
                        selected = prefs.theme == t,
                        onClick = { vm.setTheme(t) },
                        label = { Text(t.lowercase().replaceFirstChar { c -> c.uppercase() }) }
                    )
                }
            }
            SliderRow("Card text size", prefs.textScale, 0.8f..1.6f, { "${(it * 100).roundToInt()}%" }) {
                vm.setTextScale(it)
            }
            SwitchRow("Card animations", prefs.animations) { vm.setAnimations(it) }
        }

        Section("Studying") {
            SwitchRow("Spaced repetition enabled", prefs.srEnabled) { vm.setSrEnabled(it) }
            Text("Default study mode")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = prefs.defaultMode == Mode.SR, enabled = prefs.srEnabled,
                    onClick = { vm.setDefaultMode(Mode.SR) }, label = { Text("Spaced repetition") }
                )
                FilterChip(
                    selected = prefs.defaultMode == Mode.NORMAL,
                    onClick = { vm.setDefaultMode(Mode.NORMAL) }, label = { Text("Normal") }
                )
            }
            SliderRow("New cards per day", prefs.newPerDay.toFloat(), 0f..100f, { "${it.roundToInt()}" }) {
                vm.setNewPerDay(it.roundToInt())
            }
            SliderRow("Reviews per day", prefs.reviewPerDay.toFloat(), 0f..500f, { "${it.roundToInt()}" }) {
                vm.setReviewPerDay(it.roundToInt())
            }
            Text(
                "Turning spaced repetition off keeps all scheduling and review history.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Section("Reminders") {
            SwitchRow("Daily study reminder", prefs.reminder) { on ->
                if (on && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    vm.setReminder(on)
                }
            }
        }

        Section("Backup & data") {
            Button(onClick = { backupLauncher.launch("memodeck_backup.json") }, modifier = Modifier.fillMaxWidth()) {
                Text("Create JSON backup")
            }
            OutlinedButton(
                onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Restore from backup") }
            OutlinedButton(onClick = { confirmErase = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Erase all data")
            }
        }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Restore backup") },
            text = {
                Text("Replace deletes everything currently in the app first. Merge adds the backup's decks and cards and skips ones that already exist.")
            },
            confirmButton = {
                TextButton(onClick = { vm.restoreFrom(uri, true); restoreUri = null }) { Text("Replace") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { restoreUri = null }) { Text("Cancel") }
                    TextButton(onClick = { vm.restoreFrom(uri, false); restoreUri = null }) { Text("Merge") }
                }
            }
        )
    }
    if (confirmErase) {
        ConfirmDialog(
            "Erase all data?",
            "All decks, cards, review history and imported media will be permanently deleted.",
            "Erase", { confirmErase = false }
        ) { vm.eraseAll(); confirmErase = false }
    }
}
