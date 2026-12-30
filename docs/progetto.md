# Ortix Tastiera: intento, criteri, decisioni

> Documento "issue-first": finché non esiste un repo pubblico, questa è la issue di riferimento. Committente: Alan.

## Intento

Una tastiera Android con la scrittura a scorrimento, come Gboard, ma privata: non ha accesso a internet e non parla con
nessuno. Le impostazioni stanno in una cartella scelta da Alan, in file leggibili; se la cartella è condivisa con Syncthing,
i suoi dispositivi si ritrovano uguali. Quando due dispositivi si contraddicono, l'app propone una correzione e decide Alan.

## Criteri di accettazione

1. Nome «Ortix Tastiera», `it.ortix.tastiera`, installabile accanto a CleverKeys. Italiano principale, inglese secondario,
   layout italiano con le accentate a portata di dito. In italiano primo avvio, sincronizzazione, conflitti, impostazioni.
2. Aspetto iniziale pulito. Le funzioni avanzate ci sono ancora, ma dietro una voce.
3. Nessun permesso `INTERNET` nel manifesto finale dell'APK, nessun Google Play Services, nessuna telemetria.
4. Campi password e modalità incognito: niente apprendimento, niente cronologia appunti.
5. Cartella scelta con il selettore di Android. File JSON per impostazioni, layout, tema, dizionario e scorciatoie; misure e
   vibrazione separate per dispositivo.
6. Nella cartella non finiscono mai testo digitato, appunti, tracce degli swipe, dati dei campi password. Le parole apprese da
   sole ci vanno solo se Alan lo accende.
7. Copie `.sync-conflict` e doppie modifiche gestite: ciò che non si contraddice si unisce da solo, il resto si chiede.
   Copia prima di ogni unione, annullamento, cancellazioni che non ricompaiono, file rotti che non azzerano nulla.
8. La tastiera funziona sempre: senza cartella, senza permesso, a telefono appena riavviato. Mentre si scrive non si leggono
   file della cartella.
9. Swipe italiano misurato su almeno 200 parole con tracce sintetiche, e dichiarato come tale.

## Base

Fork di [CleverKeys](https://github.com/tribixbite/CleverKeys) di tribixbite (ramo `main`, `e67523cd7`, 2.0.0 in arrivo), a sua
volta riscrittura di Unexpected Keyboard di Jules Aguillon. Motore di swipe proprio e aperto: rete CTC in ONNX, dizionario ad
albero e decodificatore geometrico di riserva. La libreria di swipe di Google è chiusa e non redistribuibile: qui non c'è, non
viene scaricata e non viene cercata.

Il codice originale resta nel pacchetto `tribixbite.cleverkeys`; quello nuovo sta in `it.ortix.tastiera`. Si vede chi ha scritto
cosa e si possono ancora prendere correzioni dall'originale.

## Licenze

Verificate nel repository (`NOTICE`, `LICENSES/`) il 26/12/2026.

| Parte | Origine | Licenza | Si può redistribuire |
|---|---|---|---|
| Codice | CleverKeys, Unexpected Keyboard | GPL-3.0 | sì, con il sorgente |
| Modello di swipe `ctc_swipe_encoder.onnx` | addestrato da CleverKeys | GPL-3.0 | sì |
| Dati di addestramento (non inclusi) | FUTO swipe.futo.org, How-We-Swipe | MIT | sì, con attribuzione |
| Dizionari it, en, es, fr, de, pt, sv | wordfreq; scelta delle parole con AOSP LatinIME | CC BY-SA 4.0 → GPL-3.0; Apache 2.0 | sì, con attribuzione |
| Contesto (`lm/it.cklm`) | Leipzig Corpora Collection, Tatoeba | CC BY 4.0, CC BY 2.0 FR | sì, con attribuzione |
| Runtime ONNX 1.21.1 | Microsoft | MIT | sì |
| Font dei simboli `special_font.ttf` | generato dagli SVG del progetto (Unexpected Keyboard) | GPL-3.0 | sì |
| Layout | Unexpected Keyboard, CleverKeys | CC0, due GPL-3.0 | sì |
| Regole ClearURLs | ClearURLs | LGPL-3.0 | sì |
| Parole chiave emoji | emojibase, Unicode CLDR | MIT, Unicode 3.0 | sì |
| Logo del procione | CleverKeys | GPL-3.0, ma è il marchio dell'originale | tolto: qui c'è il logo Ortix |

Il testo completo è nell'app, in Impostazioni → Aiuto → Licenze.

## Che cosa si salva oggi, e dove

Tutto sta nella memoria privata dell'app. **DE** è leggibile dopo il riavvio anche prima dello sblocco; **CE** solo dopo.

| Dato | Dove | Nella cartella sincronizzata |
|---|---|---|
| Impostazioni, layout, tasti extra | preferenze principali, DE | sì |
| Dizionario personale, parole escluse, priorità | stesse preferenze, DE | sì, `dizionario.json` |
| Temi personali | `custom_keyboard_themes`, DE | sì, `tema.json` |
| Scorciatoie (scorrimenti brevi) | `short_swipe_customizations.json`, DE | sì, `scorciatoie.json` |
| Parole apprese da sole (conteggi) | `user_vocabulary`, CE | solo se acceso, spento all'inizio |
| Coppie e terzetti di parole appresi | preferenze dei modelli, CE | **mai**: sono pezzi di frasi scritte |
| Scelte tra i suggerimenti, correzioni di swipe | preferenze, CE | **mai** |
| Cronologia appunti | database e file, CE | **mai** |
| Tracce degli swipe (raccolta spenta all'inizio) | database, CE | **mai** |
| Consensi: apprendimento, raccolta dati, microfono, incognito | preferenze, DE | **mai**: valgono solo sul telefono dove si danno |
| Password dei backup | cifrata con il Keystore, DE | **mai** |

L'elenco di ciò che può uscire è chiuso: una chiave che il codice non conosce non viene scritta. Un test lo controlla.

Il backup automatico di Android (che andrebbe sui server di Google) è spento: qui il backup è la cartella.

## File sincronizzati

```
<cartella scelta>/
  LEGGIMI.txt
  impostazioni.json   comportamento, lingue, correzione
  layout.json         layout e tasti extra
  tema.json           tema, aspetto, temi personali
  dizionario.json     parole aggiunte, parole escluse, priorità
  scorciatoie.json    scorrimenti brevi personalizzati
  parole-apprese.json solo se acceso
  dispositivi/<codice>.json   altezza, margini, caratteri, vibrazione di quel telefono
```

Ogni voce porta con sé la sua storia minima:

```json
{
  "app": "Ortix Tastiera",
  "tipo": "impostazioni",
  "formato": 1,
  "voci": {
    "autocapitalisation": {
      "valore": false,
      "dispositivo": "Telefono di Alan",
      "modificato": "2026-12-26T10:30:00Z",
      "versioni": { "a1b2c3d4": 2, "e5f6a7b8": 1 }
    }
  }
}
```

- `versioni` conta le modifiche fatte da ciascun dispositivo. Serve a sapere, senza fidarsi degli orologi, se una modifica è
  nata conoscendo l'altra o se le due sono indipendenti. `modificato` è solo per le persone e per il suggerimento.
- Una voce tolta resta come `"cancellato": true`: per questo non ricompare.
- Un conflitto non ancora deciso resta nella voce, sotto `alternative`: così lo vedono tutti i dispositivi.
- Si può correggere a mano un `valore`: l'app lo riconosce come una modifica nuova.
- Voci sconosciute (di una versione più nuova) restano nel file. Un `formato` più nuovo non viene toccato.

Il file in `dispositivi/` lo scrive solo il dispositivo a cui appartiene. Gli altri lo leggono solo se Alan chiede di copiarne le
misure.

## Regole di conflitto

| Caso | Che cosa succede |
|---|---|
| Voci diverse cambiate su due telefoni | unite da sole |
| Una modifica nata dopo aver visto l'altra | vince la più recente per storia, non per orologio |
| Stesso valore da due parti | nessun conflitto |
| Stessa parola aggiunta due volte con peso diverso | resta il peso più alto |
| Prima connessione: qui c'è ancora il valore di fabbrica | si prende quello della cartella |
| Due valori diversi per la stessa voce | si chiede |
| Voce tolta da una parte e cambiata dall'altra | si chiede |
| Scorciatoia o layout che apre un'altra app, arrivato da fuori | si chiede sempre prima di attivarlo |

**Suggerimento**, il primo che vale: tenere la voce cambiata invece di quella tolta (non si perde nulla); tenere il valore scelto a
mano invece di quello di fabbrica; per gli elenchi (layout, tasti extra) unire i due; altrimenti il più recente, dicendo che
dipende dagli orologi. Se gli orologi non sono credibili o le due modifiche sono quasi contemporanee, il valore già in uso qui.

Finché Alan non decide, ogni telefono tiene il valore che ha.

**Copia di sicurezza**: prima di ogni unione che cambia qualcosa, l'app salva nella sua memoria i valori del telefono e i file
letti (ultime 20). Annullare rimette i valori di prima come modifica nuova, così gli altri dispositivi la seguono.

**File rotti**: un file che non si legge non viene né usato né riscritto; le impostazioni restano. L'app lo dice e offre di
ricostruirlo. Un file mancante non è mai una cancellazione.

**Scritture**: si scrive un file provvisorio, lo si rilegge, poi prende il posto dell'altro. Android non offre, per le cartelle
scelte, una sostituzione in un solo passo: tra i due c'è un istante senza file. Se il telefono si spegne proprio lì, al giro
successivo il file rinasce dai dati nell'app, che sono completi.

## Syncthing

Senza internet l'app non può interrogare Syncthing, quindi non chiede chiavi e **non dice mai che un dispositivo è aggiornato**.
Dice solo ciò che vede: la cartella (o una superiore) contiene `.stfolder`, quindi è una cartella di Syncthing; quali
dispositivi hanno scritto qui e quando. Se il segno non c'è, spiega passo passo come condividerla.

Questo vale per una cartella scelta a mano. Con la cartella di Ortix lo stato lo dice Ortix (qui sotto).

## Cartella di Ortix (dalla 0.1.7)

La cartella predefinita è `Ortix/Tastiera`, chiesta a Ortix (contratto 2, `it/ortix/centro/CentroOrtix.kt` copiato
com'è). Si collega la stessa sincronia di sempre all'Uri che Ortix autorizza. Quando: `SceltaOrtix`. Stato,
condivisione e revoca si vedono in «Sincronizzazione»; la scelta di un'altra cartella resta. Criteri in
`docs/cartella-ortix-017.md`.

## Quando si sincronizza

Fuori dalla digitazione, in un filo a bassa priorità: tre secondi dopo che la tastiera si è chiusa, all'apertura della pagina
di sincronizzazione e con il tasto «Sincronizza ora». Se qui non è cambiato nulla, le chiusure della tastiera fanno al massimo un giro ogni cinque minuti. Mai prima dello sblocco. Se la tastiera si riapre a metà, le modifiche in arrivo aspettano.
Conseguenza: su un telefono fermo le novità arrivano al primo uso successivo, non subito.

## Aspetto e valori iniziali

Le sezioni avanzate delle impostazioni (gesti, scia, GIF, voce, motore) stanno dietro il tasto «Mostra tutte le funzioni»;
la ricerca le trova comunque. Italiano e inglese sono attivi insieme.

Le emoji usano il font del telefono: il componente che all'avvio poteva chiederne uno a Google Play Services è spento.

Tema «Ortix Tastiera» con i colori comuni della serie Ortix, chiaro e scuro automatici; gli altri stili restano a scelta. Angoli dei tasti senza sigle, scia semplice. I gesti sugli angoli funzionano ancora, e
le scritte si riaccendono dalle impostazioni. Apprendimento spento all'inizio, come nell'originale.

Layout italiano: QWERTY. Un breve scorrimento in alto sulla vocale scrive la sua accentata più usata; tenendola premuta si
vedono i segni disponibili e si sceglie scorrendo. L'assegnazione di nuovi segni dal riquadro è spenta all'inizio.

## Lo scorrimento in italiano (dalla 0.1.2)

Nei dizionari il rango di una parola è già un logaritmo della sua frequenza; il motore ne prendeva un altro, e parole molto
diverse per uso finivano quasi alla pari. Solo per l'italiano il peso della frequenza è ora lineare nel rango (0,016 per unità).

Misure con tracce sintetiche, prima scelta, dalla 0.1.1 alla 0.1.2. Gli insiemi sono dichiarati in
`src/test/kotlin/it/ortix/tastiera/GestiItaliani.kt`; quello di verifica ha altre parole e un altro generatore di gesti e non
è servito a scegliere la correzione.

| Insieme | 0.1.1 | 0.1.2 |
|---|---|---|
| Sviluppo, 1032 gesti | 860 (83,3%) | 861 (83,4%) |
| Verifica, 905 gesti | 800 (88,4%) | 799 (88,3%) |
| Parole rare, estrazione diversa da quella di taratura, 500 gesti | 372 (74,4%) | 386 (77,2%) |

Migliorano un poco le parole comuni e quelle rare. Le doppie perdono qualche gesto (197 → 193 su 240 nello sviluppo) e le
coppie come «copia» e «coppia» restano circa a metà: il gesto è quasi lo stesso, e le prove fatte (riconoscere la sosta o il
cerchietto sulla doppia, usare la parola precedente) non hanno dato un guadagno. Le parole rare di taratura e di controllo
sono estrazioni diverse dai ranghi 100-200 del dizionario italiano.

Confronto tra due versioni: `scripts/ortix-confronta-gesti.py prima.tsv dopo.tsv`.

## Tasto emoji (dalla 0.1.2)

Nei layout non c'è più un tasto emoji dedicato: si aprono scorrendo dalla virgola (nello stile iOS dal tasto `123`), e lo
spazio lasciato libero va alla barra.

## Simboli sui tasti (dalla 0.1.3)

Ogni lettera del layout italiano ha un simbolo piccolo nell'angolo, nelle posizioni di Gboard italiano: cifre sulla prima fila,
`@ # € _ & - + ( )` sulla seconda, `* " ' : ; ! ?` sulla terza. Si scrive tenendo premuto il tasto. Sulle vocali, tenendo
premuto, il simbolo sta al centro e le accentate attorno. Le pagine `?123` e `=\<` seguono la stessa disposizione.

Nel layout il simbolo è l'attributo `hint` del tasto, non uno scorrimento: i gesti brevi e lo swipe non lo vedono, e le misure
dei gesti sono identiche alla 0.1.2. L'interruttore «Simboli sui tasti» (`symbol_hints`, acceso in partenza) lo spegne.
Confronto con Gboard, fonti e posizioni non verificate: `docs/simboli.md`.

## Correzioni italiane allo spazio (dalla 0.1.4)

Dopo la correzione normale, premendo lo spazio, `it.ortix.tastiera.CorrezioniItaliane` rimette lo spazio mancante fra due parole
comuni, corregge più tasti vicini sbagliati nelle parole lunghe e mette accenti e apostrofi nei casi sicuri («così», «un po'»,
«c'è un», «non è», «lui è qui»). Vale solo con l'italiano fra le lingue e dove la correzione è ammessa; il tasto indietro
subito dopo annulla. Criteri, scelte e limiti: `docs/correzione-014.md`. Il dizionario è annotato in `docs/DIPENDENZE.md`.

## Diagnosi della correzione (dalla 0.1.5)

La correzione lavora solo con i suggerimenti di parole accesi. Le impostazioni principali mostrano «Correzione: attiva» o
perché è ferma, con dizionario, lingua, esito dell'ultimo spazio, un campo di prova e il tasto «Ripara la correzione»
(`it.ortix.tastiera.DiagnosiCorrezione`, solo conteggi e motivi). Il primo avvio della 0.1.5 riaccende i suggerimenti a chi ha
Correzione accesa. Ritrovamenti e criteri: `docs/correzione-015.md`.

## Parole italiane da non toccare (dalla 0.1.6)

Il dizionario non ha molte forme coniugate né i verbi con il pronome attaccato: `it.ortix.tastiera.FormeItaliane` le riconosce
e il correttore le lascia, come le parole con la maiuscola a metà frase. Lo spazio battuto dopo un annullamento con cancella
non si raddoppia. Criteri e misure: `docs/correzione-016.md`.

## Cose che l'app non fa

- Non sa se Syncthing funziona, né se gli altri dispositivi hanno ricevuto i file.
- Non unisce in tempo reale: vedi sopra.
- Non può riconoscere la navigazione in incognito se il campo non lo dichiara. Per questo c'è anche un interruttore manuale.
