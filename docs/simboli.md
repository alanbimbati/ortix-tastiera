# Simboli: confronto con Gboard italiano

Scritto il 29/12/2026 per la 0.1.3. Si copia solo la **posizione** dei caratteri: nessuna icona, grafica, suono o codice di Google.

## Fonti

| Sigla | Fonte | Che cosa dimostra |
|---|---|---|
| F1 | [Schermata di Gboard, lettere con simboli](https://www.computerworld.com/article/1612658/gboard-settings-android.html) (Computerworld, inglese USA, con riga dei numeri) | posizione dei simboli sulla seconda e terza fila |
| F2 | [Schermata di Gboard, pagina `?123`](https://www.computerworld.com/article/1663400/gboard-android-typing-shortcuts.html) (Computerworld, inglese USA) | prima pagina e riga in basso |
| F3 | [AOSP LatinIME](https://android.googlesource.com/platform/packages/inputmethods/LatinIME), `key_styles_currency*.xml`, `rowkeys_symbols*.xml`, `donottranslate-more-keys.xml` (Apache 2.0) | in Italia la moneta è € con $ ¢ £ ¥ come varianti; varianti dei simboli; disposizione della seconda pagina |
| F4 | [Descrizione di terzi delle pagine di Gboard](https://github.com/anomalyco/hex/pull/2678), da emulatore in inglese | seconda pagina `=\<` |

**Nessuna schermata di Gboard in italiano.** Le differenze italiane (€ al posto di $) vengono da F3, che è la tastiera Android
di base da cui Gboard è nata, non Gboard: sono segnate «non verificata».

## Lettere (simbolo nell'angolo, tenendo premuto)

| Tasti | Gboard | 0.1.2 | 0.1.3 | Verifica |
|---|---|---|---|---|
| q w e r t y u i o p | 1 2 3 4 5 6 7 8 9 0 | cifre, solo con un piccolo scorrimento in alto a destra | uguale, anche tenendo premuto | Gboard senza riga dei numeri: comportamento noto, **non verificato** su schermata |
| a s d | @ # € | niente | @ # € | @ # F1; € F3, **non verificata** (F1 ha $) |
| f g h j k l | _ & - + ( ) | niente | _ & - + ( ) | F1 |
| z x c v b n m | * " ' : ; ! ? | niente | * " ' : ; ! ? | F1 |

Vocali: tenendo premuto compaiono insieme il simbolo al centro e le accentate attorno (à; è é; ì; ò; ù; su «e» resta anche €).
Lasciando senza muoversi si scrive il simbolo; scorrendo, l'accentata.

### Tenere premuto e swipe

La soglia è la stessa di prima (600 ms) e uno swipe che parte subito non ne è toccato. Se il dito sta fermo e poi parte:

- sui tasti che hanno solo il simbolo, il simbolo viene lasciato cadere e la parola si scrive;
- sui tasti con un menu (le vocali con le accentate, e quelli con comandi come copia o taglia) la parola non parte, come nella
  0.1.2; trascinando lontano non si scrive niente.

## Prima pagina `?123`

| Fila | Gboard | 0.1.2 | 0.1.3 | Verifica |
|---|---|---|---|---|
| 1 | 1 2 3 4 5 6 7 8 9 0 | uguale | uguale | F2 |
| 2 | @ # € _ & - + ( ) / | + × ÷ = / _ < > [ ] | come Gboard | F2; € F3, **non verificata** |
| 3 | `=\<` * " ' : ; ! ? ⌫ | ! @ # € % ^ & * ( ) | come Gboard | F2 |
| 4 (solo 0.1.2) | | `1/2` - ' " : ; , ? ⌫ | tolta | |
| basso | ABC , 12/34 spazio . invio | ABC , spazio . invio | ABC , 1234 spazio . invio | F2 |

## Seconda pagina `=\<`

| Fila | Gboard | 0.1.2 | 0.1.3 | Verifica |
|---|---|---|---|---|
| 1 | ~ ` \| • √ π ÷ × § ∆ | cifre | come Gboard | F4; F3 ha ¶ al posto di §: ¶ è la variante |
| 2 | £ ¢ $ ¥ ^ ° = { } \ | ` ~ \ \| { } € £ ¥ ₩ | come Gboard | F4 ha € dove qui c'è $; lo scambio per l'italiano è **non verificato** |
| 3 | `?123` % © ® ™ ✓ [ ] ⌫ | ° • ○ ● □ ■ ♤ ♡ ◇ ♧ | come Gboard | F4 |
| 4 (solo 0.1.2) | | `2/2` ☆ ▪ ¤ 《 》 ¡ ¿ ⌫ | tolta | |
| basso | ABC < 12/34 spazio > invio | ABC , spazio . invio | ABC , < spazio > . invio | disposizione F3: virgola e punto restano al loro posto |

## Differenze volute

- Nella seconda pagina virgola e punto restano, con `<` e `>` accanto allo spazio; Gboard recente li mette al loro posto.
- Niente tasto emoji (tolto nella 0.1.2): sta sulla virgola, con impostazioni, appunti e GIF.
- Il tempo di pressione resta quello dell'app (600 ms); Gboard parte più corto. Si regola in Impostazioni.
- Le varianti si scelgono scorrendo attorno al tasto (riquadro 3×3), non su una fila sopra il tasto.

## Interruttore

«Simboli sui tasti» (acceso in partenza) sta nelle impostazioni essenziali e in Aspetto. Spento, le lettere tornano come nella
0.1.2. Le pagine `?123` non dipendono dall'interruttore. Chi ha scritto una disposizione propria non riceve simboli: li ha solo
il file della disposizione che li dichiara (`hint="…"`).
