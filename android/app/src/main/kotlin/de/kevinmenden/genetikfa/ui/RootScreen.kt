package de.kevinmenden.genetikfa.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.ui.cards.CardsScreen
import de.kevinmenden.genetikfa.ui.data.DataScreen
import de.kevinmenden.genetikfa.ui.library.LibraryScreen
import de.kevinmenden.genetikfa.ui.notes.NotesScreen
import de.kevinmenden.genetikfa.ui.today.TodayScreen
import de.kevinmenden.genetikfa.ui.visuals.VisualsScreen

enum class Tab(val key: String, val label: String, val icon: ImageVector) {
    TODAY("today", "Heute", Icons.Outlined.WbSunny),
    LIBRARY("library", "Bibliothek", Icons.Outlined.LibraryBooks),
    CARDS("cards", "Karten", Icons.Outlined.Style),
    NOTES("notes", "Notizen", Icons.Outlined.EditNote),
    VISUALS("visuals", "Visualisierungen", Icons.Outlined.AutoGraph),
}

/** Hauptnavigation: auf dem Tablet als Leiste links, auf dem Handy unten. */
@Composable
fun RootScreen(container: AppContainer, initialTab: Tab = Tab.TODAY, initiallyShowData: Boolean = false) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var showData by rememberSaveable { mutableStateOf(initiallyShowData) }
    NavigationSuiteScaffold(navigationSuiteItems = {
        Tab.entries.forEach { t ->
            item(selected = t == tab, onClick = { tab = t }, icon = { Icon(t.icon, contentDescription = null) }, label = { Text(t.label) })
        }
    }) {
        when (tab) {
            Tab.TODAY -> TodayScreen(container, onOpenData = { showData = true }, onOpenTab = { tab = it })
            Tab.LIBRARY -> LibraryScreen(container)
            Tab.CARDS -> CardsScreen(container)
            Tab.NOTES -> NotesScreen(container)
            Tab.VISUALS -> VisualsScreen(container)
        }
    }
    if (showData) DataScreen(container, onDismiss = { showData = false })
}
