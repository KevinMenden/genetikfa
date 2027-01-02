package de.kevinmenden.genetikfa.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Versionen:
 * 1 = App 0.5 (Bücher, Markierungen mit Strichen, Karten, Wiederholungen, Visualisierungen)
 * 2 = Falltraining (+ cases, case_attempts)
 * 3 = Lernplan (+ topic_checks)
 * 4 = Fehler melden (+ error_reports)
 *
 * Neue Version: Entities ändern, `version` erhöhen, Migration unten ergänzen (oder AutoMigration),
 * Schema-Datei unter app/schemas einchecken, Test in MigrationTest. Nie destruktiv migrieren.
 */
@Database(
    entities = [BookEntity::class, HighlightEntity::class, CardEntity::class, ReviewEntity::class, VisualEntity::class,
        CaseEntity::class, CaseAttemptEntity::class, TopicCheckEntity::class, ErrorReportEntity::class],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun books(): BookDao
    abstract fun highlights(): HighlightDao
    abstract fun cards(): CardDao
    abstract fun reviews(): ReviewDao
    abstract fun visuals(): VisualDao
    abstract fun cases(): CaseDao
    abstract fun topics(): TopicCheckDao
    abstract fun reports(): ErrorReportDao

    companion object {
        const val NAME = "genetikfa.db"

        /** Alle Migrationen in Reihenfolge. Hier ergänzen, nie entfernen. */
        val MIGRATIONS: Array<Migration> = arrayOf(
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `cases` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `specJson` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `modifiedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `case_attempts` (`id` TEXT NOT NULL, `caseId` TEXT NOT NULL, `stepsJson` TEXT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, `finishedAt` INTEGER, `modifiedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_case_attempts_caseId` ON `case_attempts` (`caseId`)")
                }
            },
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `topic_checks` (`id` TEXT NOT NULL, `topicId` TEXT NOT NULL, `rating` INTEGER NOT NULL, " +
                        "`checkedAt` INTEGER NOT NULL, `modifiedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_topic_checks_topicId` ON `topic_checks` (`topicId`)")
                }
            },
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `error_reports` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `targetId` TEXT NOT NULL, " +
                        "`topicId` TEXT, `title` TEXT NOT NULL, `excerpt` TEXT NOT NULL, `source` TEXT, `reason` TEXT NOT NULL, " +
                        "`comment` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `resolvedAt` INTEGER, `modifiedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_error_reports_targetId` ON `error_reports` (`targetId`)")
                }
            },
        )

        fun build(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
                // Absichtlich KEIN fallbackToDestructiveMigration: lieber abstürzen als Daten löschen
                .build()
    }
}
