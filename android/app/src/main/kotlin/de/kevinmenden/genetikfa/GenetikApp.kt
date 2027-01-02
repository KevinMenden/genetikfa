package de.kevinmenden.genetikfa

import android.app.Application
import android.content.Context
import de.kevinmenden.genetikfa.data.AiService
import de.kevinmenden.genetikfa.data.AiSettings
import de.kevinmenden.genetikfa.data.AppDatabase
import de.kevinmenden.genetikfa.data.KnowledgeBase
import de.kevinmenden.genetikfa.data.SecretStore
import de.kevinmenden.genetikfa.data.BackupService
import de.kevinmenden.genetikfa.data.BookStore
import de.kevinmenden.genetikfa.data.StudyActions
import de.kevinmenden.genetikfa.data.StudyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Alles, was die Oberfläche braucht, an einer Stelle (ohne DI-Framework). */
class AppContainer(context: Context, val db: AppDatabase) {
    val appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val books = BookStore(context, db)
    val study = StudyRepository(db, appVersion)
    val actions = StudyActions(db)
    val backup = BackupService(context, study)
    val settings = Settings(context)
    val secrets = SecretStore(context)
    val aiSettings = AiSettings(context)
    val knowledge = KnowledgeBase(context)
    val ai = AiService(secrets, aiSettings, knowledge)
    /** Nur für CI: Reader meldet über eine Datei, dass Markierungen gesetzt sind */
    var ciSignals = false
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Standard: Mitte 2028, änderbar */
    var examDate: LocalDate
        get() = prefs.getString("examDate", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.of(2028, 6, 15)
        set(v) = prefs.edit().putString("examDate", v.toString()).apply()

    var newCardsPerDay: Int
        get() = prefs.getInt("newCardsPerDay", 20)
        set(v) = prefs.edit().putInt("newCardsPerDay", v).apply()

    /**
     * Lesefortschritt zu Tagesbeginn (für das Leseziel im Lernplan). Beim ersten Aufruf des Tages
     * wird der aktuelle Stand gemerkt. Nur ein Hilfswert, kein Lernstand.
     */
    fun readingStart(bookId: String, today: LocalDate, current: Double): Double {
        val key = "$today|$bookId"
        val saved = prefs.getString("readingStart", null)
        if (saved != null && saved.substringBeforeLast('|') == key) saved.substringAfterLast('|').toDoubleOrNull()?.let { return minOf(it, current) }
        prefs.edit().putString("readingStart", "$key|$current").apply()
        return current
    }

    /** Schriftgröße im Reader in Prozent */
    var readerTextZoom: Int
        get() = prefs.getInt("readerTextZoom", 100)
        set(v) = prefs.edit().putInt("readerTextZoom", v).apply()

    /** serif, sans oder publisher */
    var readerFont: String
        get() = prefs.getString("readerFont", "serif") ?: "serif"
        set(v) = prefs.edit().putString("readerFont", v).apply()

    /** Mit dem Finger zeichnen (sonst nur mit dem Stift, der Finger scrollt) */
    var inkWithFinger: Boolean
        get() = prefs.getBoolean("inkWithFinger", false)
        set(v) = prefs.edit().putBoolean("inkWithFinger", v).apply()
}

class GenetikApp : Application() {
    lateinit var container: AppContainer
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, AppDatabase.build(this))
        scope.launch {
            container.books.ensureDemoBook()
            container.backup.backupIfDue()
        }
    }
}
