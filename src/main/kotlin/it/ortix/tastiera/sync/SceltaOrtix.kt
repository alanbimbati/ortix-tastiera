package it.ortix.tastiera.sync

/** Quando la cartella assegnata da Ortix diventa quella della tastiera (docs/cartella-ortix-017.md). */
object SceltaOrtix {
    const val PROPRIA = "Ortix/Tastiera"

    /**
     * @param cartella quella collegata adesso, o nulla
     * @param documento il suo identificativo (`primary:…`), se è una cartella della memoria del telefono
     * @param assegnata il documento della cartella che Ortix assegna alla tastiera, o nullo se non ne ha
     * @return vero se si deve collegare (o tenere aggiornata) la cartella di Ortix senza chiedere altro
     */
    fun prendere(stato: Stato, documento: String?, assegnata: String?): Boolean = when {
        assegnata == null -> false
        stato.cartella == null -> !stato.ortixNo
        // Già quella di Ortix: la segue anche se Ortix le ha cambiato posto.
        stato.ortix -> true
        // Scelta a mano: resta com'è, a meno che sia proprio la stessa cartella.
        else -> documento == assegnata
    }
}
