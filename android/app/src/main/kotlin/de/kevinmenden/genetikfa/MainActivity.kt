package de.kevinmenden.genetikfa

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import de.kevinmenden.genetikfa.data.DemoData
import de.kevinmenden.genetikfa.ui.RootScreen
import de.kevinmenden.genetikfa.ui.Tab
import de.kevinmenden.genetikfa.ui.reader.ReaderTarget
import de.kevinmenden.genetikfa.ui.theme.GenetikTheme
import kotlinx.coroutines.launch

/**
 * Startoptionen (nur Debug-Builds, für CI-Screenshots im Emulator):
 *   adb shell am start -n de.kevinmenden.genetikfa.debug/de.kevinmenden.genetikfa.MainActivity \
 *     --es tab visuals --ez demo true --es open demo-book --es highlight DEMO-HL-0 --ez review true --ez ci true
 */
class MainActivity : ComponentActivity() {
    /** Nur Debug/CI: Visualisierung direkt öffnen, z. B. „example:pedigree-ar“ */
    private var visual: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as GenetikApp).container
        val tab = Tab.entries.firstOrNull { it.key == intent.getStringExtra("tab") } ?: Tab.TODAY
        val debug = BuildConfig.DEBUG && savedInstanceState == null
        container.ciSignals = debug && intent.getBooleanExtra("ci", false)
        val demo = debug && intent.getBooleanExtra("demo", false)
        val open = if (debug) intent.getStringExtra("open") else null
        val highlight = if (debug) intent.getStringExtra("highlight") else null
        val review = debug && intent.getBooleanExtra("review", false)
        visual = if (debug) intent.getStringExtra("visual") else null

        if (demo || open == "demo-book") {
            lifecycleScope.launch {
                if (demo) DemoData.seed(container.db, container.books)
                val book = container.books.ensureDemoBook()
                show(container, tab, if (open != null) ReaderTarget(book.id, highlight, visual) else null, review)
            }
        } else {
            show(container, tab, null, review)
        }
    }

    private fun show(container: AppContainer, tab: Tab, reader: ReaderTarget?, review: Boolean) {
        setContent {
            GenetikTheme { RootScreen(container, initialTab = tab, initialReader = reader, initiallyReviewing = review,
                initialVisual = visual) }
        }
    }

}
