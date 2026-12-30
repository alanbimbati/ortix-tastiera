# 0.1.4: correzione in italiano

Scritto il 29/12/2026.

## Segnalazione

«La tastiera non corregge nulla»: nei messaggi scritti dal telefono (Android 16) restano errori di battitura.

## Che cosa fa la 0.1.3, misurato

Installazione pulita sul telefono di prova (Android 7.1.2), campo dei messaggi e campi di prova con i vari `inputType`.

- Il dizionario italiano è nell'APK; correzione automatica, suggerimenti, lingua italiana e maiuscole sono accesi in partenza.
- «ancofa», «scribere», «domsni», «grazei», «perche», «piu», «citta», «lanno», «dellacqua» si correggono; il tasto indietro
  annulla.
- **Non** si correggono: spazio mancante («tropporumore», «nonlo», «comeva»), tre tasti vicini sbagliati («dispiacefevve»),
  «e» per «è», «c'è», «un po'», «cosi».
- Un campo che dichiara «nessun suggerimento» (come il terminale di Orca mobile) si corregge lo stesso, anche se l'app
  risponde lentamente. Solo i campi password non si correggono, di proposito.

Il «nulla» segnalato **non è riprodotto**. Da sapere: se l'interruttore Correzione è acceso sul telefono e se corregge in
un'altra app.

## Criteri di accettazione

1. Appena installata: suggerimenti sopra i tasti, correzione allo spazio, maiuscola a inizio frase.
2. Spazio mancante fra due parole comuni, anche con una lettera della fila in basso al posto dello spazio.
3. Parole di almeno 8 lettere con due (da 11, tre) tasti vicini sbagliati.
4. «cosi» → «così», «ce un» → «c'è un», «un po» → «un po'», «non e» → «non è», «lui e qui» → «lui è qui».
5. Il tasto indietro subito dopo annulla e ridà esattamente ciò che era scritto.
6. Nessuna parola del dizionario italiano viene spezzata o cambiata dalle regole nuove (salvo «cosi», «pero», «cioe», «cè», «nè»).
7. Niente nei campi password, nei terminali, in indirizzi e percorsi, o con la correzione spenta.
8. Permessi invariati, nessuna rete, nessun dizionario nuovo.

## Scelte

- «e» diventa «è» solo nei casi elencati nel codice (`CorrezioniItaliane`): nel dubbio resta «e».
- Le regole agiscono allo spazio, come la correzione esistente; la barra dei suggerimenti non le anticipa.
- Nessuna opzione «correggi anche dove l'app non lo chiede»: la tastiera lo fa già.
- Parole imparate in `Ortix/Tastiera`: la cartella condivisa esiste già dalla 0.1.0 e le comprende; non cambia nulla.
