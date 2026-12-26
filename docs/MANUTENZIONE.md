# Manutenzione di Ortix Tastiera

**Serve**: JDK 17, Android SDK 34 con build-tools 34, Python 3. Gradle 8.10.2 si scarica da solo, con impronta verificata.

## Comandi
| Cosa | Comando |
|---|---|
| APK firmato | `scripts/ortix-rilascio.sh`, risultato in `build/outputs/apk/release/` |
| Test veloci (tutti) | `scripts/gradle-guard.sh runPureTests` |
| Test con Android simulato | `scripts/gradle-guard.sh runMockTests -PmockShard=0/3`, poi `1/3` e `2/3` |
| Una sola classe | aggiungi `-PtestClass=NomeClasse` |
| Misura dello swipe italiano | è un test; la tabella esce in `build/ortix/swipe-italiano.md` |

Gradle si lancia sempre tramite `gradle-guard.sh`. Per ogni versione nuova alza `VERSION_PATCH` (o `VERSION_MINOR`) in `build.gradle`: il resto si calcola da lì.

**Chiave di firma**: `~/.config/ortix-tastiera/`. Se si perde, l'app installata non si può più aggiornare: tienine una copia.

## Dipendenze
Versioni fisse in `build.gradle`; quelle indirette sono bloccate in `gradle.lockfile`. Dopo un cambio rigenera il blocco con
`scripts/gradle-guard.sh assembleDebug assembleDebugAndroidTest compileReleaseKotlin --write-locks`.
Ciò che non passa da Gradle è in `docs/componenti.json`; attribuzioni complete in `NOTICE`.

## Novità da CleverKeys
Base attuale: `e67523cd7`. Il remoto `upstream` è di sola lettura.
1. `git fetch upstream`, poi `git log e67523cd7..upstream/main`.
2. Per una correzione singola `git cherry-pick -x <commit>`; per una versione intera `git merge` su un ramo a parte.
3. Rifai tutti i test, la misura dello swipe e il controllo dei permessi, poi aggiorna la base qui, in `NOTICE` e in `componenti.json`.

Il codice Ortix sta in `src/main/kotlin/it/ortix/tastiera/` e i testi in `res/values*/ortix.xml`. I conflitti più probabili sono
in `LauncherActivity` (riscritta), `SettingsScreen`, `KeyboardLooks`, `MaterialThemeManager`, `Config` e nei file `strings.xml`.

## Punti fragili
- **Permessi**: `aapt2 dump badging` sull'APK finale non deve mai mostrare INTERNET, nemmeno da una libreria nuova.
- **Impostazione nuova**: va classificata in `PoliticaChiavi.kt` (condivisa, del dispositivo o privata) e nominata in `Etichette.kt`.
- **Formato dei file condivisi**: ha un numero di versione (`Formato.kt`). Se cambia, continua a leggere i vecchi: altri telefoni possono non essere aggiornati.
- **Scrittura nella cartella**: Android non offre la sostituzione atomica. La copia buona resta nell'app e un file a metà viene riconosciuto e rifatto.
- **`LOCAL_BUILD=true`** produce un APK che registra il testo digitato: solo per prove, mai da distribuire.
- **ONNX Runtime** è l'unica parte nativa: aggiornandola controlla l'allineamento a 16 KB e la misura dello swipe.
- **Ortix File**: quando avrà la sua API, il collegamento si aggiunge come nuova `Origine` (`Interfacce.kt`).
