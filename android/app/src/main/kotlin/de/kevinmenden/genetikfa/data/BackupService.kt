package de.kevinmenden.genetikfa.data

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.time.LocalDate

/**
 * Tägliche Sicherung des Lernstands als Export-Datei, an zwei Orten:
 * 1. files/Sicherungen (gehört der App, ist im Android-Cloud-Backup enthalten)
 * 2. Dokumente/GenetikFA/Sicherungen (sichtbar in der Dateien-App, übersteht auch eine Deinstallation)
 * Eine Sicherung kann über Daten › Importieren wieder eingelesen werden.
 */
class BackupService(private val context: Context, private val repo: StudyRepository) {
    private val prefs = context.getSharedPreferences("backup", Context.MODE_PRIVATE)
    val internalDir: File get() = File(context.filesDir, "Sicherungen").apply { mkdirs() }

    companion object {
        const val KEEP = 14
        const val PUBLIC_PATH = "Documents/GenetikFA/Sicherungen"
        private const val TAG = "Backup"
    }

    val lastBackupDate: String? get() = prefs.getString("lastDate", null)

    /** Einmal am Tag beim Start; nichts tun, wenn es nichts zu sichern gibt. */
    suspend fun backupIfDue(today: LocalDate = LocalDate.now()) {
        if (lastBackupDate == today.toString()) return
        backup(today)
    }

    /** Schreibt die Sicherung. Fehler werden protokolliert, löschen aber nie Daten. */
    suspend fun backup(today: LocalDate = LocalDate.now()): String? {
        val export = repo.export()
        if (export.highlights.isEmpty() && export.cards.isEmpty() && export.visuals.isNullOrEmpty()) return null
        val name = "GenetikFA-$today.json"
        val json = export.toJson()
        runCatching {
            File(internalDir, name).writeText(json)
            internalDir.listFiles { f -> f.name.startsWith("GenetikFA-") }?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { it.delete() }
        }.onFailure { Log.w(TAG, "Interne Sicherung fehlgeschlagen", it) }
        runCatching { writePublic(name, json) }.onFailure { Log.w(TAG, "Sicherung in Dokumente fehlgeschlagen", it) }
        prefs.edit().putString("lastDate", today.toString()).apply()
        return name
    }

    private fun writePublic(name: String, json: String) {
        val resolver = context.contentResolver
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        // Gleichnamige Datei von heute ersetzen
        resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
            arrayOf("$PUBLIC_PATH%", name), null)?.use { c ->
            while (c.moveToNext()) resolver.delete(android.content.ContentUris.withAppendedId(collection, c.getLong(0)), null, null)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/GenetikFA/Sicherungen")
        }
        val uri = resolver.insert(collection, values) ?: return
        resolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
        // Alte eigene Sicherungen aufräumen
        val old = mutableListOf<Pair<Long, String>>()
        resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("$PUBLIC_PATH%"), null)?.use { c ->
            while (c.moveToNext()) old += c.getLong(0) to c.getString(1)
        }
        old.filter { it.second.startsWith("GenetikFA-") }.sortedByDescending { it.second }.drop(KEEP).forEach {
            runCatching { resolver.delete(android.content.ContentUris.withAppendedId(collection, it.first), null, null) }
        }
    }
}
