package de.kevinmenden.genetikfa.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Versionen:
 * 1 = App 0.5 (Bücher, Markierungen mit Strichen, Karten, Wiederholungen, Visualisierungen)
 *
 * Neue Version: Entities ändern, `version` erhöhen, Migration unten ergänzen (oder AutoMigration),
 * Schema-Datei unter app/schemas einchecken, Test in MigrationTest. Nie destruktiv migrieren.
 */
@Database(
    entities = [BookEntity::class, HighlightEntity::class, CardEntity::class, ReviewEntity::class, VisualEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun books(): BookDao
    abstract fun highlights(): HighlightDao
    abstract fun cards(): CardDao
    abstract fun reviews(): ReviewDao
    abstract fun visuals(): VisualDao

    companion object {
        const val NAME = "genetikfa.db"

        /** Alle Migrationen in Reihenfolge. Hier ergänzen, nie entfernen. */
        val MIGRATIONS: Array<Migration> = arrayOf()

        fun build(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
                // Absichtlich KEIN fallbackToDestructiveMigration: lieber abstürzen als Daten löschen
                .build()
    }
}
