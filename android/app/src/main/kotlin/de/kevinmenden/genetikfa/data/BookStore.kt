package de.kevinmenden.genetikfa.data

import android.content.Context
import android.net.Uri
import de.kevinmenden.genetikfa.core.DemoBook
import de.kevinmenden.genetikfa.core.EPUBPackage
import de.kevinmenden.genetikfa.core.EPUBReader
import de.kevinmenden.genetikfa.core.GenetikJson
import de.kevinmenden.genetikfa.core.newId
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Bücher liegen entpackt unter files/books/<Ordner>. Das EPUB selbst kommt nur über die Dateiauswahl
 * der Nutzerin in die App, nie ins Repo, in Builds, Logs oder Screenshots.
 */
class BookStore(private val context: Context, private val db: AppDatabase) {
    val booksDir: File get() = File(context.filesDir, "books").apply { mkdirs() }

    fun folder(book: BookEntity) = File(booksDir, book.folderName)

    fun pkg(book: BookEntity): EPUBPackage = GenetikJson.decodeFromString(EPUBPackage.serializer(), book.packageJson)

    /** Importiert ein EPUB aus der Dateiauswahl. Gleiches Buch (gleiche Kennung) wird ersetzt, Markierungen bleiben. */
    suspend fun import(uri: Uri): BookEntity {
        val tmp = File(context.cacheDir, "import-${System.nanoTime()}.epub")
        try {
            context.contentResolver.openInputStream(uri)!!.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            return importFile(tmp)
        } finally {
            tmp.delete()
        }
    }

    suspend fun importFile(file: File): BookEntity {
        val folderName = newId()
        val dir = File(booksDir, folderName)
        val pkg = try {
            EPUBReader.unpack(file, dir)
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
        return save(pkg, folderName)
    }

    /** Legt das eingebaute Beispielbuch an, falls es fehlt. */
    suspend fun ensureDemoBook(): BookEntity = demoLock.withLock {
        db.books().byIdentifier(DemoBook.IDENTIFIER)?.let { return it }
        // Erst in einen eigenen Ordner schreiben, damit sich zwei Aufrufe nie gegenseitig die Dateien löschen
        val folderName = "demo-${newId()}"
        val dir = File(booksDir, folderName)
        DemoBook.write(dir)
        save(EPUBReader.parse(dir), folderName)
    }

    private companion object {
        val demoLock = Mutex()
    }

    private suspend fun save(pkg: EPUBPackage, folderName: String): BookEntity {
        val existing = pkg.identifier?.let { db.books().byIdentifier(it) }
        val book = BookEntity(
            id = existing?.id ?: newId(),
            title = pkg.title, author = pkg.author, epubIdentifier = pkg.identifier,
            folderName = folderName,
            packageJson = GenetikJson.encodeToString(EPUBPackage.serializer(), pkg),
            addedAt = existing?.addedAt ?: System.currentTimeMillis(),
            lastOpenedAt = existing?.lastOpenedAt, lastHref = existing?.lastHref,
            lastProgression = existing?.lastProgression ?: 0.0,
        )
        db.books().upsert(book)
        if (existing != null && existing.folderName != folderName) File(booksDir, existing.folderName).deleteRecursively()
        return book
    }
}
