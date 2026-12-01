# Poliziesco G.S.O.

Poliziesco G.S.O. è un gioco a sviluppo orizzontale in stile cartone animato.
Due agenti di polizia pattugliano la città: Simon e la sua collega.
I ladri in pigiama a righe scappano con un sacco di banconote.
Il giocatore spara ai ladri. Simon raccoglie i soldi e guadagna punti.

Il gioco è uno solo e funziona in due modi:
- **versione web** (iPhone, Android, computer): cartella `docs/`;
- **app Android**: la stessa versione web, inclusa nell'app, senza bisogno di connessione.

## 1. Personaggi

| Personaggio | Descrizione |
|---|---|
| Simon (poliziotto) | Il personaggio del mockup in divisa: berretto blu con stemma, camicia azzurra, distintivo, pistola. Lo controlla il giocatore. |
| La collega (poliziotta) | Capelli corti e dritti (caschetto con frangia), berretto e divisa. Spara da sola al ladro più vicino alla fuga. |
| I ladri | Pigiama a righe bianche e nere, mascherina, berretto di lana, sacco di banconote sulle spalle. Il ladro con il sacco dorato vale di più e resiste a 2 colpi. |

## 2. Come si gioca

1. Toccare **Gioca!** nel menu.
2. Tenere il telefono in orizzontale.
3. Toccare lo schermo per iniziare. Parte la sirena e il conto alla rovescia.
4. Toccare un punto dello schermo: Simon spara in quella direzione.
5. Un ladro colpito finisce K.O. e lascia cadere il sacco.
6. Simon corre a raccogliere il sacco e torna al suo posto.

Note:
- Mentre Simon raccoglie i soldi non può sparare. La collega lo copre.
- I sacchi non raccolti escono dallo schermo a sinistra e si perdono.
- Dal livello 2 alcuni ladri saltano per schivare i colpi.

### 2.1 Punti e regole

| Evento | Effetto |
|---|---|
| Sacco normale raccolto | da € 500 a € 1.250 |
| Sacco dorato raccolto | € 2.500 |
| Ladro scappato (esce a destra) | −1 distintivo |
| 3 distintivi persi | Fine del turno |

- Il livello aumenta ogni 25 secondi. I ladri diventano più veloci e più numerosi.
- Il punteggio è il totale dei soldi recuperati. L'app salva il record.

## 3. Versione web (iPhone e altri dispositivi)

Indirizzo, dopo l'attivazione di GitHub Pages: https://robertobissoli-star.github.io/FlipWork/

### 3.1 Attivare GitHub Pages (una sola volta)

1. Aprire https://github.com/robertobissoli-star/FlipWork/settings/pages
2. In **Build and deployment > Source**, selezionare **Deploy from a branch**.
3. In **Branch**, selezionare `claude/android-flipper-game-app-bp11k7` e la cartella `/docs`.
4. Premere **Save**.
5. Attendere da 1 a 2 minuti.

### 3.2 Installare il gioco su iPhone

1. Aprire l'indirizzo del gioco con **Safari**.
2. Premere **Condividi**.
3. Premere **Aggiungi alla schermata Home**.
4. Aprire **Poliziesco** dall'icona sulla schermata Home.

Note:
- Dopo la prima apertura il gioco funziona anche senza connessione.
- Su iPhone la musica parte dopo il primo tocco. La vibrazione non è disponibile.
- Per pubblicare una nuova versione web: modificare i file in `docs/` e aumentare il numero in `CACHE` nel file `docs/sw.js` (es. `poliziesco-gso-v2`).

## 4. App Android

### 4.1 Ottenere l'APK

- Con i Secrets di firma configurati (sezione 4.3): scaricare **PoliziescoGSO.apk** da https://github.com/robertobissoli-star/FlipWork/releases/latest
- Senza Secrets: aprire **Actions > Build APK**, aprire l'ultima esecuzione verde e scaricare l'artefatto **PoliziescoGSO-apk** (file ZIP).

### 4.2 Installare l'app

1. Copiare il file `PoliziescoGSO.apk` sul telefono.
2. Aprire il file.
3. Autorizzare l'installazione da origini sconosciute, se Android la richiede.
4. Premere **Installa**.

Requisiti: Android 7.0 o successivo. L'app è compilata per Android 17 (API 37).
Nota: Poliziesco G.S.O. è un'app nuova. Non sostituisce Simon Lemon, Kappaman o FlipWork.

### 4.3 Chiave di firma e aggiornamenti in app

Gli aggiornamenti in app richiedono una chiave di firma fissa nei **Secrets** del repository.

1. Aprire il file `signing-secrets.txt` ricevuto dallo sviluppatore.
2. Aprire su GitHub: **Settings > Secrets and variables > Actions**.
3. Creare il secret `SIGNING_KEYSTORE_BASE64` con il testo lungo del file.
4. Creare il secret `SIGNING_PASSWORD` con la password del file.
5. Aprire **Actions > Build APK** e premere **Run workflow**.

Con i Secrets configurati, all'avvio l'app propone le nuove versioni pubblicate su GitHub.

## 5. Schermata di avvio

La schermata di avvio è una locandina in stile anni '70: i due agenti in posa d'azione, schiena contro schiena, sopra il titolo **POLIZIESCO G.S.O.**.
Il pulsante **Compra il libro** apre https://amzn.eu/d/0jldOF6u.
Toccare lo schermo per entrare nel menu.

## 6. Grafica del poliziotto

Gli sprite del poliziotto derivano dagli sprite di Simon del mockup.
Lo script `tools/make_cop_sprites.py` ricolora maglia, cappello e scarpe e aggiunge visiera, stemma, distintivo, pistola e mazzetta di banconote.

```
python3 tools/make_cop_sprites.py <cartella con simon_*.png> docs/img
```

Gli sprite di Simon sorgente si ottengono dal mockup con `tools/extract_sprites.py`.
Poliziotta, ladri, città e locandina sono disegnati dal codice (`docs/game.js`).

## 7. Struttura del progetto

| File | Funzione |
|---|---|
| `docs/game.js` | Gioco completo: schermate, personaggi, fisica, suoni, musica |
| `docs/index.html` | Pagina del gioco |
| `docs/img/cop_*.png` | Sprite del poliziotto |
| `docs/sw.js`, `docs/manifest.webmanifest` | Funzionamento senza connessione e installazione sulla Home |
| `app/src/main/java/it/poliziescogso/MainActivity.kt` | App Android: mostra il gioco web, apre i link, vibrazione, aggiornamenti |
| `app/src/main/java/it/poliziescogso/Updater.kt` | Aggiornamento in app da GitHub |
| `tools/make_cop_sprites.py` | Sprite del poliziotto da quelli di Simon |
| `tools/extract_sprites.py` | Ritaglio degli sprite dal mockup |

## 8. Compilare in locale

1. Installare Android Studio o l'Android SDK (API 37) e Java 21.
2. Eseguire il comando `./gradlew assembleDebug`.
3. Prendere l'APK in `app/build/outputs/apk/debug/app-debug.apk`.

Per provare la versione web: eseguire `python3 -m http.server` nella cartella `docs/` e aprire http://localhost:8000.

## 9. Privacy

- Il gioco non usa foto né dati personali.
- Record e impostazioni restano sul dispositivo.
- L'app Android usa Internet solo per gli aggiornamenti (GitHub) e per aprire il link del libro.
