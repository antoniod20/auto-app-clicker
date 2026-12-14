# auto-app-clicker

Piccola app Android che cerca a schermo, dentro le app che scegli, le parole di un file di testo e te le mostra oppure ci clicca sopra.

Scegli un file `.txt` (una parola o frase per riga) e una o più app di destinazione. Quando apri una di quelle app compare un pulsante flottante: premendolo, WindClicker legge il testo visibile e ti dice quali parole del file ci sono, oppure clicca quella trovata.

## Funzionalità

- **File parole**: scegli un `.txt` esistente o creane uno nuovo dove vuoi; editor integrato con *Seleziona tutto*, *Incolla* e *Salva*.
- **App di destinazione**: puoi sceglierne più di una; il pulsante compare solo dentro le app scelte e sparisce quando esci.
- **Pulsante flottante** trascinabile; la posizione viene ricordata.
- **Tre modalità**:
  - **Messaggio**: mostra le parole trovate a schermo.
  - **Click**: se trova una sola corrispondenza la clicca; se non ne trova o ne trova più di una vibra per 3 secondi e mostra cosa ha trovato.
  - **Continuo**: cerca e clicca a intervalli regolari (da 0,5 a 10 s, regolabili con uno slider) finché non ripremi il pulsante, che diventa rosso mentre è attivo. In caso di errore vibra e continua a riprovare.
- **Ricerca a parole intere** e senza distinzione tra maiuscole e minuscole (`gatto` non trova `gattone`). La stessa parola presente più volte conta come ambigua.
- **OCR di riserva**: se il testo non è leggibile tramite l'accessibilità (giochi, app disegnate su canvas), WindClicker fa uno screenshot e lo analizza con ML Kit Text Recognition (modello scaricato da Google Play Services).
- **Interruttore On/Off** nella barra in alto.
- **Diagnostica**: tieni premuto il pulsante flottante per vedere cosa legge il servizio (app riconosciuta, parole del file, testi a schermo).

## Requisiti

- Android 8.0 (API 26) o superiore; l'OCR richiede Android 11 (API 30) o superiore.
- Google Play Services per l'OCR.

## Compilazione

Serve l'Android SDK (compileSdk 36) e un JDK recente. Il progetto usa Gradle 9.2 e Android Gradle Plugin 8.13.

```bash
./gradlew assembleStandardDebug
```

L'APK viene creato in `app/build/outputs/apk/standard/debug/`. Con un telefono collegato via adb:

```bash
./gradlew installStandardDebug
```

## Primo avvio

1. **Servizio di accessibilità**: dalla scheda 1 apri le impostazioni e attiva WindClicker. Su Android 13+ con APK installati fuori dal Play Store l'interruttore può essere bloccato: vai in *Impostazioni → App → WindClicker → ⋮ → Consenti impostazioni con restrizioni*.
2. **File parole**: scegli o crea il file `.txt`.
3. **App di destinazione**: spunta le app in cui usare il pulsante (anche più di una) e premi *Salva*.
4. **Modalità**: Messaggio, Click o Continuo.

Se compare l'avviso sull'ottimizzazione della batteria, escludi l'app: alcuni produttori (Samsung, Oppo, Xiaomi) chiudono i servizi in background e il pulsante sparisce.

## Permessi

| Permesso | Perché |
|---|---|
| Servizio di accessibilità | Leggere il testo a schermo, mostrare il pulsante, cliccare, fare lo screenshot per l'OCR |
| `VIBRATE` | Vibrazione quando serve il tuo intervento |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Chiedere l'esclusione dall'ottimizzazione della batteria |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Aggiunti dalla libreria ML Kit di Google Play Services |

L'elenco delle app usa una dichiarazione `<queries>` limitata alle app avviabili, non `QUERY_ALL_PACKAGES`.

Il testo letto a schermo resta sul telefono: il codice di WindClicker non lo invia da nessuna parte e l'OCR gira in locale tramite Google Play Services.

## Limiti

- Le app che bloccano gli screenshot (banche, alcune app di operatori) non possono essere analizzate con l'OCR; il testo viene comunque letto tramite l'accessibilità quando l'app lo espone.
- Il testo disegnato come immagine viene riconosciuto solo dall'OCR, che può sbagliare con caratteri stilizzati o molto piccoli.

## Licenza

[MIT](LICENSE)
