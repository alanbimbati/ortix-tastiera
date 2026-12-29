package it.ortix.tastiera

/**
 * Insieme dichiarato dei gesti di swipe italiano (attività 97). Fissato e misurato sulla 0.1.1
 * PRIMA di toccare il riconoscimento: non si aggiunge né si toglie una parola per migliorare un numero.
 *
 * Due insiemi senza parole in comune:
 * - SVILUPPO: serve a capire gli errori e a tarare la correzione. Tracce di `GeoTraceSynthesizer`.
 * - VERIFICA: non si usa per tarare. Parole diverse e un generatore di gesti diverso ([DitoSintetico]).
 */
object GestiItaliani {

    private fun parole(s: String): List<String> = s.trim().split(Regex("\\s+"))

    val SVILUPPO: Map<String, List<String>> = linkedMapOf(
        "comuni" to parole(
            """
            ciao grazie prego buongiorno buonasera casa lavoro tempo giorno anno mondo uomo donna
            bambino amico amica madre padre strada scuola libro acqua pane vino macchina treno mare
            sole notte sera oggi domani ieri sempre mai ancora adesso dopo prima quando dove come
            quanto quale chi cosa niente molto poco tanto troppo bene male meglio grande piccolo
            nuovo vecchio bello buono parlare mangiare andare venire fare dire sapere volere potere
            vedere sentire scrivere comprare aspettare trovare portare tornare arrivare chiamare
            telefono messaggio domanda risposta riunione settimana mese famiglia questo quello
            quindi allora invece davvero forse almeno sono siamo hai della nella
            """,
        ),
        "doppie" to parole(
            """
            mamma nonno sette otto tutto tutti fatto detto letto latte gatto cappello spalla bella
            ragazzo ragazza pizza piazza palazzo prezzo pezzo mezzo tetto petto freddo leggero
            oggetto soggetto progetto abbastanza abbiamo dobbiamo vorrei correre terra guerra birra
            carro troppo gruppo
            """,
        ),
        "coppie" to parole(
            """
            copia coppia pala palla nono sete casa cassa capello note caro pena penna sera serra
            tuta fato rosa rossa cane canne camino cammino sono sonno dona eco ecco pane panne
            """,
        ),
        "frase" to parole("vedo i ragazzi").filter { it.length > 1 }, // «i» si tocca, non si scorre
    )

    val VERIFICA: Map<String, List<String>> = linkedMapOf(
        "comuni" to parole(
            """
            arrivederci scusa fratello sorella figlio figlia marito moglie cucina camera finestra
            porta tavolo sedia giardino piazza città paese chiesa negozio spesa soldi banca posta
            ufficio collega capo cliente biglietto viaggio vacanza albergo aeroporto autobus
            bicicletta strade pioggia neve vento caldo estate inverno primavera autunno minuto
            secondo pranzo cena colazione frutta verdura carne pesce formaggio uova zucchero sale
            olio bicchiere piatto coltello forchetta vestito scarpe camicia maglia testa occhi
            bocca mano piede cuore salute dottore farmacia medicina aiuto favore piacere presto
            tardi subito insieme lontano vicino sopra sotto dentro fuori avanti indietro anche
            però perché così già più giocare lavorare studiare pensare credere capire ricordare
            guardare ascoltare camminare guidare pagare vendere cercare perdere vincere
            """,
        ),
        "doppie" to parole(
            """
            fratello sorella bicchiere settembre ottobre novembre maggio oggi aprile quattro
            occhi orecchio braccio ginocchio pancia collo cappotto pullman gonna giacca borsa
            sabbia nebbia pioggia ghiaccio fiamma gomma cassetto cuscino armadio corridoio
            giallo verde rosso azzurro successo interesse passeggiata bellissimo attimo appunto
            arrivo aspetta allora accordo affitto aggiungere annuncio
            """,
        ),
        "coppie" to parole(
            """
            papa pappa tori torri moto motto baco bacco sano sanno mole molle risa rissa
            papà pala velo vello nona nonna cala calla soffitto camera
            """,
        ),
    )

    /** Parole di verifica: quelle non già in [SVILUPPO], così i due insiemi restano separati. */
    fun verifica(): Map<String, List<String>> {
        val gia = SVILUPPO.values.flatten().toSet()
        return VERIFICA.mapValues { (_, v) -> v.filterNot { it in gia }.distinct() }
    }
}
