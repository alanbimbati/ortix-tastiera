package it.ortix.tastiera.sync

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserManager
import android.util.Log
import com.google.gson.JsonElement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Ciò che la schermata mostra. */
data class Vista(
    val stato: Stato,
    val nomeCartella: String?,
    val segnale: Segnale?,
    val conflitti: List<Conflitto>,
    val daConfermare: List<DaConfermare>,
    val copie: List<Copia>,
    val errore: Errore? = null,
    val inCorso: Boolean = false,
) {
    enum class Errore { CARTELLA, INTERNO }
}

/**
 * Quando e dove gira la sincronizzazione: un solo filo a bassa priorità, mai quello della tastiera, mai
 * prima dello sblocco. La tastiera chiama solo [tastieraAperta] e [tastieraChiusa], che non toccano file.
 */
object OrtixSync {
    private const val TAG = "OrtixSync"
    private const val DOPO_LA_CHIUSURA_S = 3L

    /** Chiusure ravvicinate senza modifiche: un giro ogni tanto basta. */
    private const val RESPIRO_MS = 5 * 60_000L

    private val filo by lazy {
        ScheduledThreadPoolExecutor(1) { r ->
            Thread({ runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }; r.run() }, "ortix-sync")
        }.apply { setKeepAliveTime(30, TimeUnit.SECONDS); allowCoreThreadTimeOut(true); removeOnCancelPolicy = true }
    }

    @Volatile private var aperta = false
    @Volatile private var modificato = true
    @Volatile private var ultimoGiro = 0L
    @Volatile private var inAttesa: ScheduledFuture<*>? = null
    @Volatile private var applicando = false

    @SuppressLint("StaticFieldLeak") // il contesto è quello dell'applicazione
    private var motore: Sincronizzatore? = null

    private val _vista = MutableStateFlow<Vista?>(null)
    val vista: StateFlow<Vista?> = _vista

    // ── Chiamate dalla tastiera (filo principale: niente file) ─────────────

    fun tastieraAperta() {
        aperta = true
        inAttesa?.cancel(false)
        inAttesa = null
    }

    fun tastieraChiusa(contesto: Context) {
        aperta = false
        val app = contesto.applicationContext
        inAttesa?.cancel(false)
        inAttesa = filo.schedule({ protetto { automatico(app) } }, DOPO_LA_CHIUSURA_S, TimeUnit.SECONDS)
    }

    /** Una preferenza è cambiata qui: alla prossima chiusura il giro non aspetta. */
    fun preferenzaCambiata() { if (!applicando) modificato = true }

    // ── Chiamate dalle schermate ───────────────────────────────────────────

    /** C'è una cartella con il permesso ancora valido? Una domanda al sistema, nessun file. */
    fun haCartella(contesto: Context): Boolean = permessa(contesto) != null

    private fun permessa(contesto: Context): Uri? = runCatching {
        contesto.contentResolver.persistedUriPermissions
            .firstOrNull { it.isReadPermission && it.isWritePermission && it.uri.pathSegments.firstOrNull() == "tree" }?.uri
    }.getOrNull()

    fun aperturaApp(contesto: Context) = fai(contesto) { giro(it, manuale = false) }
    fun adesso(contesto: Context) = fai(contesto) { giro(it, manuale = true) }

    fun scegli(contesto: Context, albero: Uri) {
        val cr = contesto.applicationContext.contentResolver
        val modi = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val prima = permessa(contesto)
        cr.takePersistableUriPermission(albero, modi)
        if (prima != null && prima != albero) runCatching { cr.releasePersistableUriPermission(prima, modi) }
        fai(contesto) { app -> motore(app).collega(albero.toString()); giro(app, manuale = true) }
    }

    /** Smette di leggere e scrivere nella cartella. I file restano dove sono, le impostazioni pure. */
    fun scollega(contesto: Context) {
        val modi = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        permessa(contesto)?.let { u -> runCatching { contesto.contentResolver.releasePersistableUriPermission(u, modi) } }
        fai(contesto) { motore(it).collega(null) }
    }

    fun rinomina(contesto: Context, nome: String) = poiGiro(contesto) { it.rinomina(nome) }
    fun paroleApprese(contesto: Context, si: Boolean) = poiGiro(contesto) { it.paroleApprese(si) }
    fun decidi(contesto: Context, scelte: List<Pair<Conflitto, JsonElement?>>) = poiGiro(contesto) { it.decidi(scelte) }
    fun conferma(contesto: Context, d: DaConfermare, si: Boolean) = poiGiro(contesto) { it.conferma(d, si) }
    fun annulla(contesto: Context, c: Copia) = poiGiro(contesto) { it.annulla(c) }
    fun ripesca(contesto: Context, r: RigaCopia) = poiGiro(contesto) { it.ripesca(r) }
    fun ricostruisci(contesto: Context, t: Tipo) = conCartella(contesto) { m, c -> m.ricostruisci(c, t) }
    fun copiaMisure(contesto: Context, id: String) = conCartella(contesto) { m, c -> m.copiaMisure(c, id) }

    // ── Sul filo ───────────────────────────────────────────────────────────

    private fun poiGiro(contesto: Context, f: (Sincronizzatore) -> Unit) = fai(contesto) { app ->
        applico { f(motore(app)) }
        giro(app, manuale = true)
    }

    private fun conCartella(contesto: Context, f: (Sincronizzatore, Cartella) -> Unit) = fai(contesto) { app ->
        val u = permessa(app) ?: throw CartellaNonDisponibile("permesso revocato")
        applico { f(motore(app), CartellaSaf(app.contentResolver, u)) }
        giro(app, manuale = true)
    }

    private inline fun applico(f: () -> Unit) {
        applicando = true
        try { f() } finally { applicando = false }
    }

    private fun fai(contesto: Context, f: (Context) -> Unit) {
        val app = contesto.applicationContext
        filo.execute {
            if (!sbloccato(app)) return@execute
            _vista.value = _vista.value?.copy(inCorso = true)
            val errore = protetto { f(app) }
            protetto { pubblica(app, errore) }
        }
    }

    private fun automatico(app: Context) {
        if (aperta || !sbloccato(app)) return
        val fermo = System.currentTimeMillis() - ultimoGiro
        if (!modificato && fermo in 0 until RESPIRO_MS) return
        if (permessa(app) == null) return
        val errore = protetto { giro(app, manuale = false) }
        // Con la schermata aperta si aggiorna ciò che mostra; altrimenti si leggerà alla prossima apertura.
        if (_vista.value != null) pubblica(app, errore)
    }

    private fun giro(app: Context, manuale: Boolean) {
        val m = motore(app)
        val scelta = m.stato.cartella ?: return
        val u = permessa(app)?.takeIf { it.toString() == scelta } ?: throw CartellaNonDisponibile("permesso revocato")
        modificato = false
        ultimoGiro = System.currentTimeMillis()
        try {
            applico {
                val e = m.esegui(CartellaSaf(app.contentResolver, u)) { manuale || !aperta }
                if (e.interrotta) modificato = true
            }
        } catch (e: Exception) {
            modificato = true
            throw e
        }
    }

    private fun pubblica(app: Context, errore: Vista.Errore?) {
        val m = motore(app)
        val u = m.stato.cartella?.let(Uri::parse)
        _vista.value = Vista(
            stato = m.stato,
            nomeCartella = u?.let(::nome),
            segnale = u?.takeIf { errore != Vista.Errore.CARTELLA }?.let { SegnaleSyncthing.cerca(app.contentResolver, it) },
            conflitti = m.conflitti(),
            daConfermare = m.daConfermare(),
            copie = m.copie(),
            errore = errore,
        )
    }

    /** «primary:Documenti/Tastiera» → «Documenti/Tastiera». */
    private fun nome(u: Uri): String = runCatching {
        android.provider.DocumentsContract.getTreeDocumentId(u).let { it.substringAfter(':').ifEmpty { it } }
    }.getOrDefault("")

    private fun motore(app: Context): Sincronizzatore = motore ?: Sincronizzatore(
        // Memoria cifrata: qui dentro ci sono parole del dizionario personale.
        ArchivioFile(File(app.filesDir, "ortix-sync")), MagazzinoApp(app), Build.MODEL ?: "Android",
    ).also { motore = it }

    private fun sbloccato(app: Context): Boolean =
        (app.getSystemService(Context.USER_SERVICE) as? UserManager)?.isUserUnlocked ?: false

    /** Nessun errore di qui deve arrivare alla tastiera. Nel registro va solo il tipo: i messaggi possono contenere parole. */
    private fun protetto(f: () -> Unit): Vista.Errore? = try {
        f()
        null
    } catch (e: CartellaNonDisponibile) {
        Log.w(TAG, "Cartella non disponibile: ${e.message}")
        Vista.Errore.CARTELLA
    } catch (e: Throwable) { // anche memoria finita o un JSON troppo profondo: la tastiera resta viva
        Log.e(TAG, "Giro non riuscito: ${e.javaClass.name} ${e.stackTrace.firstOrNull { it.className.startsWith("it.ortix") }}")
        Vista.Errore.INTERNO
    }
}
