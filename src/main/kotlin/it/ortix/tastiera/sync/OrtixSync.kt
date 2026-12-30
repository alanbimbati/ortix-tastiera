package it.ortix.tastiera.sync

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.os.Build
import android.os.Process
import android.os.UserManager
import android.util.Log
import it.ortix.centro.CentroOrtix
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
    val ortix: VistaOrtix = VistaOrtix(installato = false),
) {
    enum class Errore { CARTELLA, INTERNO }
}

/** Ciò che Ortix dice della cartella della tastiera (contratto 2). */
data class VistaOrtix(
    val installato: Boolean,
    /** 0: installato ma non risponde. */
    val contratto: Int = 0,
    val codice: String = "",
    val spiegazione: String = "",
    /** La cartella assegnata in Ortix, accorciata; nullo se non ce n'è. */
    val assegnata: String? = null,
    val dispositivi: List<Dispositivo> = emptyList(),
    /** Coppie copia–originale. */
    val conflitti: List<Pair<String, String>> = emptyList(),
) {
    data class Dispositivo(val nome: String, val collegato: Boolean, val aggiornato: Boolean)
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
    fun haCartella(contesto: Context): Boolean = origine(contesto).qualcuna()

    /** L'unico punto che dice da dove arrivano cartella e segnale. */
    private fun origine(contesto: Context): Origine = OrigineAndroid(contesto)

    // ── Ortix ──────────────────────────────────────────────────────────────

    /**
     * Il tasto «Usa la cartella di Ortix»: se Ortix ne ha già assegnata una la si collega, altrimenti si
     * apre la sua conferma proponendo la cartella in uso, o `Ortix/Tastiera`. [fatto] sul filo principale.
     */
    fun usaOrtix(attivita: Activity, fatto: (Boolean) -> Unit) = chiedi(attivita, fatto) { centro ->
        val app = attivita.applicationContext
        applico { motore(app).riaccetta() }
        val s = centro.stato()
        if (s.assegnata && collega(app, centro, s)) {
            giro(app, manuale = true)
            true
        } else {
            val memoria = Environment.getExternalStorageDirectory()
            val mia = motore(app).stato.cartella?.let(::documento)
                ?.takeIf { it.startsWith("primary:") }?.let { File(memoria, it.removePrefix("primary:")) }
            centro.richiediCartella(attivita, (mia ?: File(memoria, SceltaOrtix.PROPRIA)).path)
        }
    }

    fun condividi(attivita: Activity, fatto: (Boolean) -> Unit) = chiedi(attivita, fatto) { it.richiediCondivisione(attivita) }
    fun smettiDiCondividere(attivita: Activity, fatto: (Boolean) -> Unit) = chiedi(attivita, fatto) { it.richiediRevoca(attivita) }

    private fun chiedi(attivita: Activity, fatto: (Boolean) -> Unit, f: (CentroOrtix) -> Boolean) {
        var ok = false
        fai(attivita) { ok = f(CentroOrtix(it)) }
        filo.execute { attivita.runOnUiThread { fatto(ok) } }
    }

    /** Collega la cartella che Ortix assegna, quando è il caso ([SceltaOrtix]). Va chiamato a ogni giro. */
    private fun allinea(app: Context) {
        val centro = CentroOrtix(app)
        val s = centro.stato()
        if (!s.disponibile || !s.assegnata) return
        val stato = motore(app).stato
        val assegnata = CentroOrtix.Percorsi.documento(s.percorso!!)
        if (SceltaOrtix.prendere(stato, stato.cartella?.let(::documento), assegnata)) collega(app, centro, s)
    }

    private fun collega(app: Context, centro: CentroOrtix, s: CentroOrtix.Stato): Boolean {
        val m = motore(app)
        val attuale = m.stato.cartella
        val origine = OrigineAndroid(app)
        val uri = centro.accesso(s)?.uri
        val cartella = when {
            uri != null -> uri.toString().also { origine.tieni(uri) }
            // Ortix non ha potuto dare l'accesso, ma è la cartella che l'utente ha già scelto.
            attuale != null && s.percorso != null && documento(attuale) == CentroOrtix.Percorsi.documento(s.percorso!!) -> attuale
            else -> return false
        }
        if (cartella != attuale) modificato = true
        applico { m.collegaOrtix(cartella, s.percorso) }
        return true
    }

    /** «primary:Documenti/Tastiera» per le cartelle della memoria del telefono, altrimenti nullo. */
    private fun documento(cartella: String): String? = runCatching {
        val u = Uri.parse(cartella)
        if (u.authority == SegnaleSyncthing.MEMORIA) DocumentsContract.getTreeDocumentId(u) else null
    }.getOrNull()

    private fun vistaOrtix(app: Context): VistaOrtix {
        val installato = CentroOrtix.impronta(app, CentroOrtix.PACCHETTO) != null
        if (!installato) return VistaOrtix(installato = false)
        val centro = CentroOrtix(app)
        val contratto = centro.contratto()
        if (contratto == 0) return VistaOrtix(installato = true)
        val s = centro.stato()
        return VistaOrtix(
            installato = true,
            contratto = contratto,
            codice = s.codice,
            spiegazione = s.spiegazione,
            assegnata = s.percorso?.let(::breve),
            dispositivi = if (s.assegnata) centro.dispositivi().map {
                VistaOrtix.Dispositivo(it.nome, it.collegato, it.aggiornato)
            } else emptyList(),
            conflitti = if (s.conflitti > 0) centro.conflitti().map { it.copia to it.originale } else emptyList(),
        )
    }

    private fun breve(percorso: String): String =
        percorso.removePrefix(Environment.getExternalStorageDirectory().path + "/")

    fun aperturaApp(contesto: Context) = fai(contesto) { giro(it, manuale = false) }
    fun adesso(contesto: Context) = fai(contesto) { giro(it, manuale = true) }

    fun scegli(contesto: Context, albero: Uri) {
        OrigineAndroid(contesto).prendi(albero)
        fai(contesto) { app -> motore(app).collega(albero.toString()); giro(app, manuale = true) }
    }

    /** Smette di leggere e scrivere nella cartella. I file restano dove sono, le impostazioni pure. */
    fun scollega(contesto: Context) {
        fai(contesto) {
            OrigineAndroid(it).lascia()
            motore(it).scollegaPerScelta()
        }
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
        val origine = origine(app)
        val scelta = motore(app).stato.cartella?.takeIf(origine::permessa)
            ?: throw CartellaNonDisponibile("permesso revocato")
        applico { f(motore(app), origine.cartella(scelta)) }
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
        if (motore(app).stato.cartella == null) {
            // Nessuna cartella: si guarda solo se Ortix ne ha assegnata una.
            protetto { allinea(app) }
            if (motore(app).stato.cartella == null) {
                modificato = false
                ultimoGiro = System.currentTimeMillis()
                return
            }
        }
        val errore = protetto { giro(app, manuale = false) }
        // Con la schermata aperta si aggiorna ciò che mostra; altrimenti si leggerà alla prossima apertura.
        if (_vista.value != null) pubblica(app, errore)
    }

    private fun giro(app: Context, manuale: Boolean) {
        allinea(app)
        val m = motore(app)
        val scelta = m.stato.cartella ?: return
        val origine = origine(app)
        if (!origine.permessa(scelta)) throw CartellaNonDisponibile("permesso revocato")
        modificato = false
        ultimoGiro = System.currentTimeMillis()
        try {
            applico {
                val e = m.esegui(origine.cartella(scelta)) { manuale || !aperta }
                if (e.interrotta) modificato = true
            }
        } catch (e: Exception) {
            modificato = true
            throw e
        }
    }

    private fun pubblica(app: Context, errore: Vista.Errore?) {
        val m = motore(app)
        val origine = origine(app)
        val scelta = m.stato.cartella
        _vista.value = Vista(
            stato = m.stato,
            nomeCartella = m.stato.percorsoOrtix?.let(::breve) ?: scelta?.let(origine::nome),
            segnale = scelta?.takeIf { errore != Vista.Errore.CARTELLA && !m.stato.ortix }?.let(origine::segnale),
            ortix = vistaOrtix(app),
            conflitti = m.conflitti(),
            daConfermare = m.daConfermare(),
            copie = m.copie(),
            errore = errore,
        )
    }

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
