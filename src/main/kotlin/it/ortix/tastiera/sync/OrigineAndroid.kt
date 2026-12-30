package it.ortix.tastiera.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/** La cartella scelta con il selettore di Android, che ne conserva il permesso. */
class OrigineAndroid(contesto: Context) : Origine {
    private val cr = contesto.applicationContext.contentResolver

    override fun permessa(scelta: String): Boolean = permessi().any { it.toString() == scelta }
    override fun qualcuna(): Boolean = permessi().isNotEmpty()

    /** «primary:Documenti/Tastiera» → «Documenti/Tastiera». */
    override fun nome(scelta: String): String = runCatching {
        DocumentsContract.getTreeDocumentId(Uri.parse(scelta)).let { it.substringAfter(':').ifEmpty { it } }
    }.getOrDefault("")

    override fun cartella(scelta: String): Cartella = CartellaSaf(cr, Uri.parse(scelta))
    override fun segnale(scelta: String): Segnale = SegnaleSyncthing.cerca(cr, Uri.parse(scelta))

    fun prendi(albero: Uri) {
        cr.takePersistableUriPermission(albero, MODI)
        tieni(albero)
    }

    /** Il permesso su [albero] c'è già: si lasciano gli altri. */
    fun tieni(albero: Uri) = permessi().filter { it != albero }.forEach { rilascia(it) }

    fun lascia() = permessi().forEach { rilascia(it) }

    private fun rilascia(u: Uri) { runCatching { cr.releasePersistableUriPermission(u, MODI) } }

    private fun permessi(): List<Uri> = runCatching {
        cr.persistedUriPermissions
            .filter { it.isReadPermission && it.isWritePermission && it.uri.pathSegments.firstOrNull() == "tree" }
            .map { it.uri }
    }.getOrDefault(emptyList())

    private companion object {
        const val MODI = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
