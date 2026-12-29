package de.kevinmenden.genetikfa

import android.app.Application
import android.content.Context
import de.kevinmenden.genetikfa.data.AppDatabase
import de.kevinmenden.genetikfa.data.BackupService
import de.kevinmenden.genetikfa.data.BookStore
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
    val backup = BackupService(context, study)
    val settings = Settings(context)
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
