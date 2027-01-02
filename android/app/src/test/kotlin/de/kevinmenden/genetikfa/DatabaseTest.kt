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

    /** Version 1 (App 0.5) → 2 (Falltraining): alte Daten bleiben, neue Tabellen sind nutzbar */
    @Test fun version1MigratesTo2WithData() {
        helper.createDatabase("migration-1-2", 1).use { db ->
            db.execSQL("INSERT INTO cards (id, bookId, highlightId, visualId, front, back, phase, stability, difficulty, due, lastReview, reps, lapses, createdAt, modifiedAt) " +
                "VALUES ('C1', NULL, NULL, NULL, 'Frage', 'Antwort', 0, 0, 0, 0, NULL, 0, 0, 0, 0)")
            db.execSQL("INSERT INTO visuals (id, title, specJson, bookId, highlightId, exampleId, noteText, favorite, createdAt, modifiedAt) " +
                "VALUES ('V1', 'Titel', '{}', NULL, NULL, NULL, '', 0, 0, 0)")
        }
        val db = helper.runMigrationsAndValidate("migration-1-2", 2, true, *AppDatabase.MIGRATIONS)
        db.query("SELECT front FROM cards WHERE id = 'C1'").use { c -> assertTrue(c.moveToFirst()); assertEquals("Frage", c.getString(0)) }
        db.query("SELECT title FROM visuals WHERE id = 'V1'").use { c -> assertTrue(c.moveToFirst()); assertEquals("Titel", c.getString(0)) }
        db.execSQL("INSERT INTO case_attempts (id, caseId, stepsJson, startedAt, finishedAt, modifiedAt) VALUES ('A1', 'dmd-junge', '[]', 1, NULL, 1)")
        db.execSQL("INSERT INTO cases (id, title, specJson, createdAt, modifiedAt) VALUES ('K1', 'Fall', '{}', 1, 1)")
        db.query("SELECT COUNT(*) FROM case_attempts").use { c -> assertTrue(c.moveToFirst()); assertEquals(1, c.getInt(0)) }
        db.close()
    }

    /** Version 2 (Falltraining) → 3 (Lernplan): Durchgänge bleiben, Selbsteinschätzungen sind nutzbar */
    @Test fun version2MigratesTo3WithData() {
        helper.createDatabase("migration-2-3", 2).use { db ->
            db.execSQL("INSERT INTO case_attempts (id, caseId, stepsJson, startedAt, finishedAt, modifiedAt) VALUES ('A1', 'dmd-junge', '[]', 1, 2, 2)")
            db.execSQL("INSERT INTO cards (id, bookId, highlightId, visualId, front, back, phase, stability, difficulty, due, lastReview, reps, lapses, createdAt, modifiedAt) " +
                "VALUES ('C1', NULL, NULL, NULL, 'Frage', 'Antwort', 0, 0, 0, 0, NULL, 0, 0, 0, 0)")
        }
        val db = helper.runMigrationsAndValidate("migration-2-3", 3, true, *AppDatabase.MIGRATIONS)
        db.query("SELECT finishedAt FROM case_attempts WHERE id = 'A1'").use { c -> assertTrue(c.moveToFirst()); assertEquals(2L, c.getLong(0)) }
        db.query("SELECT front FROM cards WHERE id = 'C1'").use { c -> assertTrue(c.moveToFirst()); assertEquals("Frage", c.getString(0)) }
        db.execSQL("INSERT INTO topic_checks (id, topicId, rating, checkedAt, modifiedAt) VALUES ('T1', 'erbgaenge-mendel', 3, 1, 1)")
        db.query("SELECT COUNT(*) FROM topic_checks").use { c -> assertTrue(c.moveToFirst()); assertEquals(1, c.getInt(0)) }
        db.close()
    }

    /** Version 3 (Lernplan) → 4 (Fehler melden): Selbsteinschätzungen bleiben, Meldungen sind nutzbar */
    @Test fun version3MigratesTo4WithData() {
        helper.createDatabase("migration-3-4", 3).use { db ->
            db.execSQL("INSERT INTO topic_checks (id, topicId, rating, checkedAt, modifiedAt) VALUES ('T1', 'erbgaenge-mendel', 3, 1, 1)")
            db.execSQL("INSERT INTO cards (id, bookId, highlightId, visualId, front, back, phase, stability, difficulty, due, lastReview, reps, lapses, createdAt, modifiedAt) " +
                "VALUES ('C1', NULL, NULL, NULL, 'Frage', 'Antwort', 2, 3.5, 5, 0, 0, 4, 1, 0, 0)")
        }
        val db = helper.runMigrationsAndValidate("migration-3-4", 4, true, *AppDatabase.MIGRATIONS)
        db.query("SELECT rating FROM topic_checks WHERE id = 'T1'").use { c -> assertTrue(c.moveToFirst()); assertEquals(3, c.getInt(0)) }
        db.query("SELECT reps, lapses FROM cards WHERE id = 'C1'").use { c -> assertTrue(c.moveToFirst()); assertEquals(4, c.getInt(0)); assertEquals(1, c.getInt(1)) }
        db.execSQL("INSERT INTO error_reports (id, kind, targetId, topicId, title, excerpt, source, reason, comment, createdAt, resolvedAt, modifiedAt) " +
            "VALUES ('R1', 'card', 'C1', NULL, 'Frage', 'Frage → Antwort', NULL, 'wrong', '', 1, NULL, 1)")
        db.query("SELECT COUNT(*) FROM error_reports WHERE resolvedAt IS NULL").use { c -> assertTrue(c.moveToFirst()); assertEquals(1, c.getInt(0)) }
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
        assertTrue(export.caseAttempts!!.isNotEmpty())
        assertTrue(export.topicChecks!!.isNotEmpty())
        assertTrue(export.errorReports!!.isNotEmpty())
        assertEquals(export.cards.size + export.highlights.size + export.reviews.size + export.visuals!!.size + export.caseAttempts!!.size +
            export.topicChecks!!.size + export.errorReports!!.size, summary.inserted)
        assertEquals(StudyExport.fromJson(export.toJson()).errorReports!!.sortedBy { it.id },
            StudyRepository(other, "test").export().errorReports!!.sortedBy { it.id })
        assertEquals(StudyExport.fromJson(export.toJson()).topicChecks!!.sortedBy { it.id },
            StudyRepository(other, "test").export().topicChecks!!.sortedBy { it.id })
        // Durchgänge kommen unverändert an (Vergleich nach JSON, der Export speichert nur Sekunden)
        assertEquals(StudyExport.fromJson(export.toJson()).caseAttempts!!.sortedBy { it.id },
            StudyRepository(other, "test").export().caseAttempts!!.sortedBy { it.id })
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
