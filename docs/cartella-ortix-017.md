# 0.1.7: la cartella predefinita è `Ortix/Tastiera`

## Intento

I dati della tastiera (impostazioni, layout, tema, dizionario personale, scorciatoie) vanno in `Ortix/Tastiera`
senza che la persona debba scegliere una cartella; da Ortix si condividono; sull'altro telefono la tastiera trova
la cartella e li mostra da sola.

## Come

- Client di Ortix copiato com'è (`it/ortix/centro/CentroOrtix.kt`, contratto 2). Nessun permesso nuovo: solo
  `<queries>` per `it.ortix.file`. `Trasloco` non serve: non si spostano file.
- La copia che la tastiera usa resta nella sua memoria privata. «Portare i dati in `Ortix/Tastiera`» vuol dire
  collegare lì la sincronia che c'è già: ogni file è scritto e riletto, niente viene tolto dal telefono.
- La conferma in Ortix è obbligatoria (la chiede Android): la si propone nella schermata iniziale e in
  «Sincronizzazione», con un tasto. Nessuna finestra all'avvio.
- «Parole apprese» resta spenta.

## Criteri di accettazione

1. Senza nessuna cartella scelta e con Ortix installato, la tastiera propone «Usa la cartella di Ortix»; dopo
   «Conferma» i file sono in `Ortix/Tastiera` e contengono i dati che c'erano.
2. Aggiornamento dalla 0.1.6 con dati nella memoria privata: dopo l'aggiornamento e la conferma i dati sono tutti
   nel telefono e nella cartella, senza doppioni. Lo stato scritto dalla 0.1.6 si legge (stesso codice dispositivo).
3. Chi ha già scelto un'altra cartella resta con quella finché non tocca lui «Usa la cartella di Ortix».
4. Se Ortix ha già una cartella per la tastiera (secondo telefono, cartella accettata) la tastiera la collega da
   sola, anche solo chiudendo la tastiera, e applica i dati.
5. «Scollega» vale: la cartella di Ortix non si ricollega da sola.
6. Stato, testi, «Condividi», «Smetti di condividere», conflitti e dispositivi come nel contratto 2; senza Ortix
   l'app va come prima e spiega che serve Ortix per condividere.
7. Nessuna chiamata a Ortix sul filo principale; mai prima dello sblocco.

## Fuori

Spostare file fra cartelle; condividere album; chiedere l'accesso ai file.
