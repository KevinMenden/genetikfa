package de.kevinmenden.genetikfa

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.kevinmenden.genetikfa.core.StudyExport
import de.kevinmenden.genetikfa.data.AppDatabase
import de.kevinmenden.genetikfa.data.BookStore
import de.kevinmenden.genetikfa.data.DemoData
import de.kevinmenden.genetikfa.data.StudyRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class) // ohne Startarbeit der App
class DatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    /**
     * Jede Datenbankversion muss sich mit Daten öffnen und auf die aktuelle Version bringen lassen.
     * Bei einer neuen Version hier einen Fall „alte Version mit Daten → neue Version“ ergänzen.
     */
    @Test fun version1OpensWithDataAndValidatesAgainstSchema() {
        helper.createDatabase("migration-test", 1).use { db ->
            db.execSQL("INSERT INTO cards (id, bookId, highlightId, visualId, front, back, phase, stability, difficulty, due, lastReview, reps, lapses, createdAt, modifiedAt) " +
                "VALUES ('C1', NULL, NULL, NULL, 'Frage', 'Antwort', 0, 0, 0, 0, NULL, 0, 0, 0, 0)")
        }
        val db = helper.runMigrationsAndValidate("migration-test", 1, true, *AppDatabase.MIGRATIONS)
        db.query("SELECT front FROM cards WHERE id = 'C1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Frage", c.getString(0))
        }
        db.close()
    }

    @Test fun exportImportRoundTrip() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        val books = BookStore(context, db)
        DemoData.seed(db, books)
        val repo = StudyRepository(db, "test")
        val export = repo.export()
        assertTrue(export.cards.isNotEmpty())
        assertTrue(export.highlights.isNotEmpty())

        // In eine leere Datenbank importieren: alles kommt an, Buch wird über die Kennung zugeordnet
        val other = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        BookStore(context, other).ensureDemoBook()
        val summary = StudyRepository(other, "test").import(StudyExport.fromJson(export.toJson()))
        assertEquals(export.cards.size + export.highlights.size + export.reviews.size + export.visuals!!.size, summary.inserted)
        assertEquals(0, summary.unknownBooks)
        assertEquals(export.cards.map { it.id }.toSet(), other.cards().all().map { it.id }.toSet())

        // Zweiter Import ändert nichts
        val again = StudyRepository(other, "test").import(export)
        assertEquals(0, again.inserted + again.updated)
        db.close(); other.close()
    }

    @Test fun importsExportFromIOS() = runTest {
        val fixture = File(System.getProperty("fixtures") ?: "../../Tests/Fixtures", "export-v1.json").readText()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        BookStore(context, db).ensureDemoBook()
        val summary = StudyRepository(db, "test").import(StudyExport.fromJson(fixture))
        assertEquals(0, summary.unknownBooks)
        assertEquals(1, db.cards().all().size)
        assertEquals(1, db.visuals().all().size)
        // Markierung hängt am lokalen Beispielbuch
        val local = db.books().all().single()
        assertEquals(local.id, db.highlights().all().single().bookId)
        db.close()
    }
}
