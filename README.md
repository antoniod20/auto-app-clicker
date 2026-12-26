# auto-app-clicker

Piccola app Android che cerca a schermo, dentro le app che scegli, le parole di un file di testo e te le mostra oppure ci clicca sopra.

Scegli un file `.txt` (una parola o frase per riga) e una o più app di destinazione. Quando apri una di quelle app compare un pulsante flottante: premendolo, TapWord legge il testo visibile e ti dice quali parole del file ci sono, oppure clicca quella trovata.

## Funzionalità

- **File parole**: scegli un `.txt` esistente o creane uno nuovo dove vuoi; editor integrato con *Seleziona tutto*, *Incolla* e *Salva*.
- **App di destinazione**: puoi sceglierne più di una; il pulsante compare solo dentro le app scelte e sparisce quando esci.
- **Pulsante flottante** trascinabile; la posizione viene ricordata.
- **Tre modalità**:
  - **Messaggio**: mostra le parole trovate a schermo.
  - **Click**: se trova una sola corrispondenza la clicca; se non ne trova o ne trova più di una vibra per 3 secondi e mostra cosa ha trovato.
  - **Continuo**: cerca e clicca a intervalli regolari (da 0,5 a 10 s, regolabili con uno slider) finché non ripremi il pulsante, che diventa rosso mentre è attivo. Se non trova la risposta continua a riprovare e vibra finché non premi il pulsante o non riesce a cliccare.
- **Intensità della vibrazione** regolabile dal 10 al 100%, con prova immediata. Sui telefoni che non la supportano diventa una vibrazione a impulsi più o meno lunghi.
- **Domande e risposte**: puoi incollare gli appunti così come sono, vedi [Formato del file](#formato-del-file).
- **Confronto a parole intere**, senza distinguere maiuscole, accenti e punteggiatura (`gatto` non trova `gattone`). La stessa risposta presente più volte conta come ambigua.
- **OCR di riserva**: se il testo non è leggibile tramite l'accessibilità (giochi, app disegnate su canvas), TapWord fa uno screenshot e lo analizza con ML Kit Text Recognition (modello scaricato da Google Play Services).
- **Interruttore On/Off** nella barra in alto.
- **Aggiornamenti**: all'apertura l'app controlla se su GitHub Releases c'è una versione più nuova; puoi scaricarla e installarla da lì (Android chiede sempre conferma).
- **Novità**: le note di ogni versione, lette dalle release su GitHub.
- **Diagnostica**: tieni premuto il pulsante flottante per vedere cosa legge il servizio (app riconosciuta, parole del file, testi a schermo).

## Formato del file

I formati si possono mescolare:

```text
- Quale scrittore spagnolo ha creato "Don Chisciotte"?
Miguel de Cervantes

pinturicchio Del Piero

Thailandese
```

- **Domanda e risposta**, su due righe o sulla stessa: la risposta viene scelta solo se sullo schermo c'è anche la domanda (almeno il 70% delle parole importanti e tutti i numeri).
- **Solo risposta**: viene scelta ovunque compaia, senza controllare la domanda. Conta solo se nessuna domanda del file corrisponde.
- La risposta deve essere scritta come l'opzione sullo schermo. Meglio non lasciare righe vuote tra domanda e risposta.
- I testi che contengono un punto interrogativo non vengono mai cliccati.

## Requisiti

- Android 8.0 (API 26) o superiore; l'OCR richiede Android 11 (API 30) o superiore.
- Google Play Services per l'OCR.

## Compilazione

Serve l'Android SDK (compileSdk 36) e un JDK recente. Il progetto usa Gradle 9.2 e Android Gradle Plugin 8.13.

```bash
./gradlew assembleDebug
```

L'APK viene creato in `app/build/outputs/apk/debug/`. Con un telefono collegato via adb:

```bash
./gradlew installDebug
```

## Pubblicare un aggiornamento

1. Aumenta `versionCode` e `versionName` in `app/build.gradle.kts`.
2. Crea l'APK firmato, sempre con la stessa chiave: con una chiave diversa Android rifiuta l'aggiornamento.
3. Crea una release su GitHub con tag `v` + `versionName` (es. `v1.2`) e allega l'APK.

## Primo avvio

1. **Servizio di accessibilità**: dalla scheda 1 apri le impostazioni e attiva TapWord. Su Android 13+ con APK installati fuori dal Play Store l'interruttore può essere bloccato: vai in *Impostazioni → App → TapWord → ⋮ → Consenti impostazioni con restrizioni*.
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
| `INTERNET` | Controllare e scaricare gli aggiornamenti da GitHub; usato anche da ML Kit |
| `ACCESS_NETWORK_STATE` | Aggiunto dalla libreria ML Kit di Google Play Services |
| `REQUEST_INSTALL_PACKAGES` | Installare gli aggiornamenti scaricati |
| `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM` | Promemoria opzionale, disattivato di default |

L'elenco delle app usa una dichiarazione `<queries>` limitata alle app avviabili, non `QUERY_ALL_PACKAGES`.

Il testo letto a schermo resta sul telefono: il codice di TapWord non lo invia da nessuna parte e l'OCR gira in locale tramite Google Play Services.

## Limiti

- Le app che bloccano gli screenshot (banche, alcune app di operatori) non possono essere analizzate con l'OCR; il testo viene comunque letto tramite l'accessibilità quando l'app lo espone.
- Il testo disegnato come immagine viene riconosciuto solo dall'OCR, che può sbagliare con caratteri stilizzati o molto piccoli.

## Licenza

[MIT](LICENSE)
