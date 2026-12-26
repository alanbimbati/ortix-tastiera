package it.ortix.tastiera.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/** La cartella scelta con il selettore di Android, che ne conserva il permesso. */
class OrigineAndroid(contesto: Context) : Origine {
    private val cr = contesto.applicationContext.contentResolver

    override fun scelta(): String? = permessa()?.toString()

    /** «primary:Documenti/Tastiera» → «Documenti/Tastiera». */
    override fun nome(scelta: String): String = runCatching {
        DocumentsContract.getTreeDocumentId(Uri.parse(scelta)).let { it.substringAfter(':').ifEmpty { it } }
    }.getOrDefault("")

    override fun cartella(scelta: String): Cartella = CartellaSaf(cr, Uri.parse(scelta))
    override fun segnale(scelta: String): Segnale = SegnaleSyncthing.cerca(cr, Uri.parse(scelta))

    fun prendi(albero: Uri) {
        val prima = permessa()
        cr.takePersistableUriPermission(albero, MODI)
        if (prima != null && prima != albero) runCatching { cr.releasePersistableUriPermission(prima, MODI) }
    }

    fun lascia() {
        permessa()?.let { u -> runCatching { cr.releasePersistableUriPermission(u, MODI) } }
    }

    private fun permessa(): Uri? = runCatching {
        cr.persistedUriPermissions
            .firstOrNull { it.isReadPermission && it.isWritePermission && it.uri.pathSegments.firstOrNull() == "tree" }?.uri
    }.getOrNull()

    private companion object {
        const val MODI = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
