package de.kevinmenden.genetikfa

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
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
        runBlocking { DemoData.seed(db, container.books) }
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
}
