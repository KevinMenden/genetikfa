package de.kevinmenden.genetikfa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import de.kevinmenden.genetikfa.core.visuals.VisualExamples
import de.kevinmenden.genetikfa.ui.theme.GenetikTheme
import de.kevinmenden.genetikfa.ui.visuals.VisualSheet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Jedes mitgelieferte Beispiel als ganze Seite (hohes Fenster, damit nichts abgeschnitten wird),
 * je einmal mit Lösungen und im Übungsmodus. Bilder unter build/outputs/roborazzi/visual-*.png
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w960dp-h3200dp-port-mdpi", application = android.app.Application::class)
class VisualScreenshotTest {
    @get:Rule val compose = createComposeRule()

    /** setContent geht nur einmal je Test, daher wird der Inhalt über einen Zustand gewechselt */
    private var current by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var dark by mutableStateOf(false)
    private var started = false

    private fun sheet(name: String, darkMode: Boolean = false, content: @Composable () -> Unit) {
        dark = darkMode
        current = content
        if (!started) {
            started = true
            compose.setContent {
                GenetikTheme(dark = dark) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Box(Modifier.testTag("sheet").width(900.dp).wrapContentHeight().padding(24.dp)) {
                            val c = current
                            if (c != null) key(c) { c() }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("sheet").captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun allExamples() {
        VisualExamples.all.forEach { ex ->
            sheet("visual-${ex.id.removePrefix("example.")}") { VisualSheet(ex.spec, hideAnswers = false) }
        }
    }

    @Test fun practiceMode() {
        listOf("example.pedigree.xlr", "example.bayes.xlr-carrier", "example.ideogram.t1122", "example.acmg.borderline").forEach { id ->
            val ex = VisualExamples.all.first { it.id == id }
            sheet("visual-uebung-${id.removePrefix("example.")}") { VisualSheet(ex.spec, hideAnswers = true) }
        }
    }

    @Test fun darkMode() {
        listOf("example.pedigree.ad", "example.imprinting.pws-as", "example.flow.diagnostics").forEach { id ->
            val ex = VisualExamples.all.first { it.id == id }
            sheet("visual-dunkel-${id.removePrefix("example.")}", darkMode = true) { VisualSheet(ex.spec, hideAnswers = false) }
        }
    }
}
