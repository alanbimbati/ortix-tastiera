package it.ortix.tastiera.sync

import android.content.ContentResolver
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.File

/** Ciò che si può sapere guardando la cartella. Nessun valore dice se un dispositivo è aggiornato: qui non si può sapere. */
enum class Segnale { QUI, SOPRA, NON_TROVATO }

/** Cerca `.stfolder`, la cartellina che Syncthing mette in cima a ogni cartella condivisa. */
object SegnaleSyncthing {
    const val NOME = ".stfolder"
    private const val MEMORIA = "com.android.externalstorage.documents"

    fun cerca(resolver: ContentResolver, albero: Uri): Segnale {
        val id = DocumentsContract.getTreeDocumentId(albero)
        if (inCartella(resolver, albero, id)) return Segnale.QUI
        // Le cartelle superiori sono fuori dal permesso: si prova dal percorso, dove Android risponde.
        val base = if (albero.authority == MEMORIA && id.startsWith("primary:")) Environment.getExternalStorageDirectory() else null
        return if (base != null && sopra(base, id.substringAfter(':')) { it.exists() }) Segnale.SOPRA else Segnale.NON_TROVATO
    }

    private fun inCartella(resolver: ContentResolver, albero: Uri, id: String): Boolean = runCatching {
        resolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(albero, id),
            arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null,
        )?.use { c -> generateSequence { if (c.moveToNext()) c.getString(0).orEmpty() else null }.any { it == NOME } } ?: false
    }.getOrDefault(false)

    /** [relativo] è il percorso della cartella scelta sotto [base]; si sale fino a [base] compresa. */
    fun sopra(base: File, relativo: String, esiste: (File) -> Boolean): Boolean {
        val parti = relativo.split('/').filter { it.isNotEmpty() }
        if (parti.any { it == ".." || it == "." }) return false
        return (parti.size - 1 downTo 0).any { n ->
            val d = parti.take(n).fold(base) { f, p -> File(f, p) }
            runCatching { esiste(File(d, NOME)) }.getOrDefault(false)
        }
    }
}
