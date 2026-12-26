package com.thor.home

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/**
 * Prête un fichier de ROM à l'émulateur qu'on lance, en lecture seule. Nécessaire pour les jeux
 * trouvés par « Chercher partout » : Android refuse qu'on transmette une adresse « file:// ».
 * Non exporté : seule l'appli à qui Thor Home accorde le droit au lancement peut lire le fichier.
 */
class RomProvider : ContentProvider() {

    companion object {
        private const val AUTHORITY = "com.thor.home.roms"

        // Même forme qu'un « document » Android, que les émulateurs savent lire
        fun uriFor(path: String): Uri =
            Uri.Builder().scheme("content").authority(AUTHORITY).appendPath("document").appendPath(path).build()
    }

    private fun fileOf(uri: Uri): File {
        val path = uri.pathSegments.getOrNull(1) ?: throw FileNotFoundException(uri.toString())
        val file = File(path).canonicalFile
        // Uniquement le stockage partagé, jamais les données privées de l'application
        if (!file.path.startsWith("/storage/") || !file.isFile) throw FileNotFoundException(path)
        return file
    }

    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("lecture seule")
        return ParcelFileDescriptor.open(fileOf(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "application/octet-stream"

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
        val file = fileOf(uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val row = columns.map<String, Any?> { column ->
            when (column) {
                OpenableColumns.DISPLAY_NAME -> file.name
                OpenableColumns.SIZE -> file.length()
                Document.COLUMN_DOCUMENT_ID -> file.path
                Document.COLUMN_MIME_TYPE -> getType(uri)
                Document.COLUMN_LAST_MODIFIED -> file.lastModified()
                Document.COLUMN_FLAGS -> 0
                "_data" -> file.path
                else -> null
            }
        }
        return MatrixCursor(columns).apply { addRow(row) }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0
}
