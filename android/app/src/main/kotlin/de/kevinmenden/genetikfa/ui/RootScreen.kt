package de.kevinmenden.genetikfa.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import de.kevinmenden.genetikfa.AppContainer
import de.kevinmenden.genetikfa.ui.cards.CardsScreen
import de.kevinmenden.genetikfa.ui.cases.CasesScreen
import de.kevinmenden.genetikfa.ui.cards.ReviewScreen
import de.kevinmenden.genetikfa.ui.reader.ReaderScreen
import de.kevinmenden.genetikfa.ui.reader.ReaderTarget
import de.kevinmenden.genetikfa.ui.data.DataScreen
import de.kevinmenden.genetikfa.ui.library.LibraryScreen
import de.kevinmenden.genetikfa.ui.notes.NotesScreen
import de.kevinmenden.genetikfa.ui.today.TodayScreen
import de.kevinmenden.genetikfa.ui.visuals.VisualsScreen

enum class Tab(val key: String, val label: String, val icon: ImageVector) {
    TODAY("today", "Heute", Icons.Outlined.WbSunny),
    LIBRARY("library", "Bibliothek", Icons.AutoMirrored.Outlined.LibraryBooks),
    CARDS("cards", "Karten", Icons.Outlined.Style),
    NOTES("notes", "Notizen", Icons.Outlined.EditNote),
    VISUALS("visuals", "Visualisierungen", Icons.Outlined.AutoGraph),
    CASES("cases", "Fälle", Icons.Outlined.MedicalServices),
}

/** Hauptnavigation: auf dem Tablet als Leiste links, auf dem Handy unten. */
@Composable
fun RootScreen(
    container: AppContainer,
    initialTab: Tab = Tab.TODAY,
    initiallyShowData: Boolean = false,
    initialReader: ReaderTarget? = null,
    initiallyReviewing: Boolean = false,
    initialVisual: String? = null,
    initiallyCreatingVisual: Boolean = false,
    initialCase: String? = null,
    initialExam: Boolean = false,
    initiallyShowPlan: Boolean = false,
    initialTopic: String? = null,
) {
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var showData by rememberSaveable { mutableStateOf(initiallyShowData) }
    var reader by remember { mutableStateOf(initialReader) }
    var reviewing by rememberSaveable { mutableStateOf(initiallyReviewing) }
    var openCase by rememberSaveable { mutableStateOf<String?>(null) }

    // Reader und Lernsitzung liegen bildschirmfüllend über der Navigation
    reader?.let { target ->
        ReaderScreen(container, target, onClose = { reader = null })
        return
    }
    if (reviewing) {
        ReviewScreen(container, onClose = { reviewing = false })
        return
    }

    NavigationSuiteScaffold(navigationSuiteItems = {
        Tab.entries.forEach { t ->
            item(selected = t == tab, onClick = { tab = t }, icon = { Icon(t.icon, contentDescription = null) }, label = { Text(t.label) })
        }
    }) {
        when (tab) {
            Tab.TODAY -> TodayScreen(container, onOpenData = { showData = true }, onOpenTab = { tab = it },
                onStartReview = { reviewing = true }, onOpenBook = { reader = ReaderTarget(it) },
                onOpenCase = { openCase = it; tab = Tab.CASES },
                initiallyShowPlan = initiallyShowPlan, initialTopic = initialTopic)
            Tab.LIBRARY -> LibraryScreen(container, onOpenBook = { reader = ReaderTarget(it) })
            Tab.CARDS -> CardsScreen(container, onStartReview = { reviewing = true })
            Tab.NOTES -> NotesScreen(container, onOpenReader = { reader = it })
            Tab.VISUALS -> VisualsScreen(container, initialVisual, initiallyCreatingVisual,
                onOpenPassage = { reader = ReaderTarget(it.bookId, it.id) })
            Tab.CASES -> CasesScreen(container, initialCase, openCase, initialExam = initialExam, onOpened = { openCase = null })
        }
    }
    if (showData) DataScreen(container, onDismiss = { showData = false })
}
