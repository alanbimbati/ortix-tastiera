# 0.1.5: perché la correzione resta ferma, e come dirlo

## Il problema

Sul telefono dell'autore la tastiera non corregge in nessuna app, con l'interruttore Correzione acceso (risposta del 30 dicembre,
sicura per la 0.1.3). Su un'installazione pulita corregge. Il telefono è arrivato alla 0.1.3 per aggiornamenti successivi.

## Cosa dice il codice

L'interruttore Correzione non basta. La correzione allo spazio si ferma, senza dirlo, anche quando:

1. «Suggerimenti di parole» è spento (sta nelle impostazioni avanzate);
2. l'italiano non è né la prima né la seconda lingua (per esempio dopo il comando «cambia lingua principale»);
3. il dizionario non è stato caricato (un errore all'avvio non veniva ritentato);
4. la parola non risulta scritta dall'utente (l'app ha spostato il cursore o riscritto il testo).

**Quale di queste valga su quel telefono non è noto.**

## Criteri di accettazione

1. Impostazioni principali: una riga «Correzione: attiva» oppure «Correzione: ferma perché …», dizionario caricato sì/no con il
   numero di parole, lingua in uso, esito dell'ultimo spazio e contatori. Nessuna parola scritta viene salvata o mostrata
   fuori dal campo di prova.
2. Un campo di prova nella stessa pagina, con cui la riga si aggiorna.
3. Un tasto «Ripara la correzione», visibile solo se ferma: riaccende correzione e suggerimenti e rimette l'italiano fra le lingue.
4. Accendere Correzione accende anche i suggerimenti, senza i quali non lavora.
5. All'apertura di un campo, se il predittore o il dizionario mancano, la tastiera riprova a caricarli.
6. Permessi invariati, nessuna rete.

## Cosa ho trovato (30 dicembre)

- **Riprodotto**: con «Suggerimenti di parole» spento la 0.1.3 non corregge nulla, in nessuna app, e l'interruttore Correzione
  resta acceso. È lo stesso sintomo segnalato. **Non so se sia il suo caso**: non ho visto quel telefono, e nel codice non ho
  trovato nulla che spenga i suggerimenti da solo. L'interruttore sta nelle impostazioni avanzate (nella 0.1.0 erano tutte in vista).
- **Non riprodotto** con gli APK arm64 consegnati, su emulatore Android 15: la catena 0.1.0 → 0.1.1 → 0.1.2 → 0.1.3 con le
  impostazioni conservate corregge a ogni passo; la battitura a due pollici con tocchi sovrapposti (fino a 45 ms fra i tasti)
  corregge.
- **Non provato**: Android 16 e il telefono vero. Sul PC c'è solo l'immagine di Android 15.

## Cosa fa la 0.1.5

- Al primo avvio dopo l'aggiornamento, una volta sola: se Correzione è accesa e i suggerimenti sono spenti, li riaccende.
- Riga di diagnosi, campo di prova e tasto «Ripara la correzione» nelle impostazioni principali (criteri 1-4).
- All'apertura di un campo riprova a caricare predittore e dizionario se mancano (criterio 5). **Questo ramo non è stato
  provato**: non ho un modo di far fallire il caricamento sull'emulatore.
