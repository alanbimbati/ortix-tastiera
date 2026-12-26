package it.ortix.tastiera.sync

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException

/** Stato e copie nella memoria privata dell'app. [AtomicFile]: chi legge trova il file vecchio o il nuovo, mai mezzo. */
class ArchivioFile(private val cartella: File) : Archivio {
    private val copie = File(cartella, "copie")

    override fun leggiStato() = leggi(File(cartella, STATO))
    override fun scriviStato(testo: String) = scrivi(File(cartella, STATO), testo)

    override fun copie(): List<String> =
        copie.list().orEmpty().filter { it.endsWith(EST) }.map { it.removeSuffix(EST) }.sorted()

    override fun leggiCopia(nome: String) = leggi(copia(nome))
    override fun scriviCopia(nome: String, testo: String) = scrivi(copia(nome), testo)
    override fun togliCopia(nome: String) = AtomicFile(copia(nome)).delete()

    private fun copia(nome: String): File {
        require(nome.isNotEmpty() && nome.all { it.isLetterOrDigit() })
        return File(copie, nome + EST)
    }

    private fun leggi(f: File): String? = try {
        AtomicFile(f).readFully().toString(Charsets.UTF_8)
    } catch (e: FileNotFoundException) {
        null
    }

    private fun scrivi(f: File, testo: String) {
        f.parentFile?.mkdirs()
        val a = AtomicFile(f)
        val o = a.startWrite()
        try {
            o.write(testo.toByteArray(Charsets.UTF_8))
            a.finishWrite(o)
        } catch (e: Exception) {
            a.failWrite(o)
            throw e
        }
    }

    private companion object {
        const val STATO = "stato.json"
        const val EST = ".json"
    }
}
