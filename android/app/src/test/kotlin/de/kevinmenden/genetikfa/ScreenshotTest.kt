package de.kevinmenden.genetikfa

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import de.kevinmenden.genetikfa.ui.cards.ReviewScreen
import de.kevinmenden.genetikfa.ui.cards.StarterCardsSheet
import de.kevinmenden.genetikfa.core.reports.ReportKind
import de.kevinmenden.genetikfa.ui.reports.ReportDialog
import de.kevinmenden.genetikfa.ui.reports.ReportTarget
import de.kevinmenden.genetikfa.ui.reports.ReportsScreen
import de.kevinmenden.genetikfa.core.research.WebResearch
import de.kevinmenden.genetikfa.ui.research.DeeperDialog
import de.kevinmenden.genetikfa.ui.ink.InkEditor
import de.kevinmenden.genetikfa.ui.notes.HighlightEditor
import de.kevinmenden.genetikfa.ui.theme.HighlightColors
import androidx.compose.runtime.Composable
import de.kevinmenden.genetikfa.data.AppDatabase
import de.kevinmenden.genetikfa.data.DemoData
import de.kevinmenden.genetikfa.ui.RootScreen
import de.kevinmenden.genetikfa.ui.Tab
import de.kevinmenden.genetikfa.ui.theme.GenetikTheme
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshots mit Demo-Daten (nur das eingebaute Beispielbuch).
 * Tablet = Galaxy Tab S10 FE quer (10,9 Zoll, 2304 x 1440), Handy zum Vergleich.
 * Aufnehmen: ./gradlew :app:recordRoborazziDebug, Bilder unter app/build/outputs/roborazzi
 */
/** 2304 x 1440 Pixel bei ca. 274 dpi ≈ 1344 x 840 dp */
private const val TABLET = "w1344dp-h840dp-land-xhdpi"
private const val PHONE = "w411dp-h891dp-port-xxhdpi"

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = TABLET, application = android.app.Application::class) // ohne Startarbeit der App
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var container: AppContainer

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        container = AppContainer(context, db)
        runBlocking {
            DemoData.seed(db, container.books)
            // Fertige Karten zu einem Thema, damit Kartenliste und Auswahl sie zeigen
            val starter = container.knowledge.starterCards
            starter.deck("hardy-weinberg")?.let { container.actions.addStarterCards(starter.entries(it).take(4)) }
        }
    }

    private fun shot(name: String, tab: Tab, dark: Boolean = false, data: Boolean = false) {
        compose.setContent { GenetikTheme(dark = dark) { RootScreen(container, initialTab = tab, initiallyShowData = data) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun today() = shot("tablet-1-heute", Tab.TODAY)
    @Test fun library() = shot("tablet-2-bibliothek", Tab.LIBRARY)
    @Test fun cards() = shot("tablet-3-karten", Tab.CARDS)
    @Test fun notes() = shot("tablet-4-notizen", Tab.NOTES)
    @Test fun visuals() = shot("tablet-5-visualisierungen", Tab.VISUALS)
    @Test fun todayDark() = shot("tablet-6-heute-dunkel", Tab.TODAY, dark = true)
    @Test fun data() = shot("tablet-7-daten", Tab.TODAY, data = true)

    @Config(qualifiers = PHONE)
    @Test fun phoneToday() = shot("phone-1-heute", Tab.TODAY)

    /** Ganzer Bildschirm inklusive Dialoge und Blätter */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun screen(name: String, content: @Composable () -> Unit) {
        compose.setContent { GenetikTheme(dark = false) { content() } }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun review() = screen("tablet-8-lernen") { ReviewScreen(container, onClose = {}, startRevealed = true) }

    @Test fun highlightEditor() = screen("tablet-9-markierung") {
        HighlightEditor(container, "DEMO-HL-0", onDismiss = {}, onShowInBook = {})
    }

    @Test fun handwriting() = screen("tablet-10-handschrift") {
        InkEditor(DemoData.demoInk(), "Wiederholungsrisiko von 50 Prozent", HighlightColors.yellow, withFinger = false,
            onWithFingerChange = {}, onDone = {})
    }

    @Config(qualifiers = PHONE)
    @Test fun phoneReview() = screen("phone-2-lernen") { ReviewScreen(container, onClose = {}) }

    @Test fun visualDetail() = screen("tablet-11-visualisierung") {
        RootScreen(container, initialTab = Tab.VISUALS, initialVisual = "saved:DEMO-VIS-example.pedigree.ad")
    }

    @Test fun visualPractice() = screen("tablet-12-ideogramm") {
        RootScreen(container, initialTab = Tab.VISUALS, initialVisual = "example:example.ideogram.t1122")
    }

    @Test fun visualCreate() = screen("tablet-13-ki") {
        RootScreen(container, initialTab = Tab.VISUALS, initiallyCreatingVisual = true)
    }

    @Config(qualifiers = PHONE)
    @Test fun phoneVisual() = screen("phone-3-visualisierung") {
        RootScreen(container, initialTab = Tab.VISUALS, initialVisual = "example:example.acmg.frameshift")
    }

    @Test fun cases() = shot("tablet-14-faelle", Tab.CASES)

    @Test fun casePlayer() = screen("tablet-15-fall") {
        RootScreen(container, initialTab = Tab.CASES, initialCase = "dmd-junge")
    }

    @Test fun caseExam() = screen("tablet-16-pruefungsmodus") {
        RootScreen(container, initialTab = Tab.CASES, initialCase = "pws-neugeborenes", initialExam = true)
    }

    @Config(qualifiers = PHONE)
    @Test fun phoneCase() = screen("phone-4-fall") {
        RootScreen(container, initialTab = Tab.CASES, initialCase = "pws-neugeborenes")
    }

    @Test fun plan() = screen("tablet-17-lernplan") {
        RootScreen(container, initialTab = Tab.TODAY, initiallyShowPlan = true)
    }

    @Test fun topic() = screen("tablet-18-thema") {
        RootScreen(container, initialTab = Tab.TODAY, initialTopic = "hardy-weinberg")
    }

    @Test fun starterCards() = screen("tablet-19-fertige-karten") {
        StarterCardsSheet(container, onDismiss = {}, initiallyOpen = "hardy-weinberg")
    }

    @Config(qualifiers = PHONE)
    @Test fun phonePlan() = screen("phone-5-lernplan") {
        RootScreen(container, initialTab = Tab.TODAY, initiallyShowPlan = true)
    }

    @Test fun reportDialog() = screen("tablet-20-fehler-melden") {
        ReviewScreen(container, onClose = {}, startRevealed = true)
        ReportDialog(container, ReportTarget(ReportKind.CARD, "DEMO-CARD-1", null, "Welcher Test steht bei Verdacht auf PWS/AS am Anfang?",
            "Welcher Test steht bei Verdacht auf PWS/AS am Anfang?\n→ Methylierungsanalyse", "eigene Karte"), onDismiss = {})
    }

    @Test fun reports() = screen("tablet-21-fehlermeldungen") { ReportsScreen(container, onDismiss = {}) }

    @Config(qualifiers = PHONE)
    @Test fun phoneReports() = screen("phone-6-fehlermeldungen") { ReportsScreen(container, onDismiss = {}) }

    /** „Tiefer gehen“ mit einer Beispielantwort (ohne Netz) */
    @Test fun deeper() = screen("tablet-22-tiefer-gehen") { DeeperDialog(container, "Chorea Huntington", onDismiss = {}, initial = demoAnswer) }

    @Config(qualifiers = PHONE)
    @Test fun phoneDeeper() = screen("phone-7-tiefer-gehen") { DeeperDialog(container, "Chorea Huntington", onDismiss = {}, initial = demoAnswer) }

    private val demoAnswer = WebResearch.Answer(
        question = "Chorea Huntington: reduzierte Penetranz",
        summary = "- 36 bis 39 CAG-Repeats: reduzierte Penetranz, Träger können lebenslang gesund bleiben (GeneReviews).\n" +
            "- Ab 40 Repeats: volle Penetranz; je länger der Repeat, desto früher meist der Beginn (GeneReviews).\n" +
            "- 27 bis 35 Repeats (intermediär): keine Erkrankung, aber Expansion bei väterlicher Weitergabe möglich (Orphanet).\n" +
            "- Prädiktive Diagnostik nur nach genetischer Beratung und Bedenkzeit, wie im GenDG vorgesehen (Gesetze im Internet).",
        sources = listOf(
            WebResearch.Source("https://www.ncbi.nlm.nih.gov/books/NBK1305/", "Huntington Disease – GeneReviews", "NCBI (GeneReviews, MedGen, ClinVar)"),
            WebResearch.Source("https://www.orpha.net/de/disease/detail/399", "Chorea Huntington", "Orphanet"),
            WebResearch.Source("https://www.gesetze-im-internet.de/gendg/__10.html", "GenDG § 10 Genetische Beratung", "Gesetze im Internet (GenDG)"),
        ),
        rejected = 1, searches = 2, cost = 0.0164, costEstimated = false, model = "mistralai/mistral-5-flash",
        date = "2027-01-02T12:00:00Z",
    )
}
