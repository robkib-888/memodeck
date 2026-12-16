package com.memodeck.flashcards.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.memodeck.flashcards.ui.screens.DecksScreen
import com.memodeck.flashcards.ui.screens.HomeScreen
import com.memodeck.flashcards.ui.screens.SettingsScreen
import com.memodeck.flashcards.ui.screens.StatisticsScreen
import com.memodeck.flashcards.ui.screens.StudyScreen
import com.memodeck.flashcards.ui.theme.MemoDeckTheme

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Filled.Home),
    Tab("decks", "Decks", Icons.Filled.Style),
    Tab("study", "Study", Icons.Filled.School),
    Tab("stats", "Stats", Icons.Filled.BarChart),
    Tab("settings", "Settings", Icons.Filled.Settings)
)

@Composable
fun MemoDeckApp(vm: MemoDeckViewModel) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val dark = when (prefs.theme) {
        "LIGHT" -> false
        "DARK" -> true
        else -> isSystemInDarkTheme()
    }
    MemoDeckTheme(dark) {
        val nav = rememberNavController()
        val snack = remember { SnackbarHostState() }
        val msg by vm.message.collectAsStateWithLifecycle()
        LaunchedEffect(msg) {
            msg?.let {
                snack.showSnackbar(it)
                vm.clearMessage()
            }
        }
        val backStack by nav.currentBackStackEntryAsState()
        val route = backStack?.destination?.route

        fun go(target: String) {
            nav.navigate(target) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        val onStudy: (Long?, String?) -> Unit = { deckId, mode ->
            vm.startStudy(deckId, mode)
            go("study")
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                NavigationBar {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { go(t.route) },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label, maxLines = 1) }
                        )
                    }
                }
            }
        ) { pad ->
            NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
                composable("home") { HomeScreen(vm, onStudy) }
                composable("decks") { DecksScreen(vm, onStudy) }
                composable("study") { StudyScreen(vm) }
                composable("stats") { StatisticsScreen(vm) }
                composable("settings") { SettingsScreen(vm) }
            }
        }
    }
}
