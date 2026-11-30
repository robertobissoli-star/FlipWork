# Simon Lemon

Simon Lemon è un gioco per Android in stile cartone animato.
Il giocatore lancia i limoni nel cesto per 60 secondi.
Ogni limone fuori dal cesto lo mangia Simon. Simon ingrassa.
Se Simon mangia più di 3 limoni, esplode e la partita finisce.

## 0. Versione web (iPhone, Android, computer)

La versione web è nella cartella `docs/`. Funziona nel browser, senza installare app.
Indirizzo, dopo l'attivazione di GitHub Pages: https://robertobissoli-star.github.io/FlipWork/

### 0.1 Attivare GitHub Pages (una sola volta)

1. Aprire il repository su GitHub.
2. Aprire **Settings > Pages**.
3. In **Build and deployment > Source**, selezionare **Deploy from a branch**.
4. In **Branch**, selezionare `claude/android-flipper-game-app-bp11k7` e la cartella `/docs`.
5. Premere **Save**.
6. Attendere 1–2 minuti. GitHub mostra l'indirizzo del sito in alto nella pagina.

### 0.2 Installare il gioco su iPhone

1. Aprire l'indirizzo del gioco con **Safari**.
2. Premere **Condividi** (quadrato con la freccia).
3. Premere **Aggiungi alla schermata Home**.
4. Premere **Aggiungi**.
5. Aprire **Simon Lemon** dall'icona sulla schermata Home.

Note:
- Su Android: aprire l'indirizzo con Chrome, poi **Menu > Aggiungi a schermata Home**.
- Dopo la prima apertura il gioco funziona anche senza connessione.
- Ruotare il telefono in orizzontale per giocare.
- Su iPhone la musica parte dopo il primo tocco. La vibrazione non è disponibile.
- Per pubblicare una nuova versione web: modificare i file in `docs/` e aumentare il numero in `CACHE` nel file `docs/sw.js` (es. `simonlemon-v2`).

## 1. Requisiti

- Android 7.0 (API 24) o successivo.
- L'app è compilata per Android 17 (API 37), la versione più recente.
- Il gioco usa lo schermo in orizzontale. Avvio, menu e impostazioni usano lo schermo in verticale.

## 2. Ottenere l'APK

GitHub Actions compila l'APK a ogni push.

- Con i Secrets di firma configurati (sezione 4): scaricare **SimonLemon.apk** da https://github.com/robertobissoli-star/FlipWork/releases/latest
- Senza Secrets: aprire **Actions > Build APK**, aprire l'ultima esecuzione verde e scaricare l'artefatto **SimonLemon-apk** (file ZIP).

## 3. Installare l'app

1. Copiare il file `SimonLemon.apk` sul telefono.
2. Aprire il file `SimonLemon.apk`.
3. Autorizzare l'installazione da origini sconosciute, se Android la richiede.
4. Premere **Installa**.

Nota: Simon Lemon è un'app nuova. Non sostituisce FlipWork o Kappaman. Per rimuoverle, disinstallarle dal telefono.

### 3.1 Errore "App non installata"

1. Controllare la versione di Android: **Impostazioni > Info sul telefono > Versione Android**. La versione minima è 7.0.
2. Disinstallare una versione precedente di Simon Lemon, se presente.
3. Scaricare di nuovo il file. Un download interrotto produce un APK danneggiato.
4. Se compare un avviso di Google Play Protect, premere **Maggiori dettagli** e poi **Installa comunque**.

## 4. Configurare la chiave di firma (una sola volta)

Gli aggiornamenti in app richiedono una chiave di firma fissa.
La chiave è nei **Secrets** del repository. Non è nel codice.

1. Aprire il file `signing-secrets.txt` ricevuto dallo sviluppatore.
2. Aprire su GitHub: **Settings > Secrets and variables > Actions**.
3. Premere **New repository secret**.
4. Scrivere il nome `SIGNING_KEYSTORE_BASE64`.
5. Incollare il testo lungo del file come valore.
6. Premere **Add secret**.
7. Ripetere i passi 3–6 con il nome `SIGNING_PASSWORD` e la password del file.
8. Aprire **Actions > Build APK** e premere **Run workflow**.

ATTENZIONE: conservare una copia di `signing-secrets.txt` in un luogo sicuro.
Non pubblicare il file e non inviarlo per email.

## 5. Aggiornare l'app

L'app controlla gli aggiornamenti a ogni avvio del menu.

1. Nella finestra **Nuova versione disponibile**, premere **Aggiorna**.
2. Alla prima volta, consentire l'installazione:
   1. Premere **Apri impostazioni**.
   2. Attivare **Consenti da questa fonte**.
   3. Tornare indietro e premere **Cerca aggiornamenti**.
3. Attendere il download.
4. Premere **Aggiorna** nella finestra di Android.

## 6. Grafica del personaggio

La grafica di Simon viene dal mockup del gioco (foglio con le pose del personaggio).
Lo script `tools/extract_sprites.py` ritaglia le pose e toglie lo sfondo.

| File in `app/src/main/res/drawable/` | Uso nel gioco |
|---|---|
| `splash_art.jpg` | Schermata di avvio SIMON LEMON |
| `simon_front.png` | Simon in piedi (attesa e mira) |
| `simon_throw.png` | Lancio del limone |
| `simon_victory.png` | Festa dopo un canestro, menu principale |
| `simon_death.png` | Simon a terra dopo l'esplosione |
| `simon_pickup.png` | Simon raccoglie il limone caduto |
| `simon_run.png` | Corsa: passo con il piede a terra |
| `simon_jump.png` | Corsa: passo in volo |
| `simon_side.png` | Corsa: partenza e frenata (profilo) |
| `lemon.png` | Limone |
| `lemon_half.png` | Pezzi di limone dell'esplosione |
| `fx_star.png` | Lampo dell'esplosione |

Per aggiornare la grafica da un nuovo mockup con la stessa disposizione:
1. Eseguire `python3 tools/extract_sprites.py <mockup.png> app/src/main/res/drawable`.
2. Controllare le immagini prodotte.
3. Eseguire il push.

### 6.1 Sfondo

Lo sfondo del gioco è un limoneto con due file di alberi:
- fila lontana: alberi piccoli, sfumati dalla foschia;
- fila vicina: alberi grandi con i limoni del mockup.

L'app disegna lo sfondo una sola volta all'avvio della partita. Le nuvole si muovono sopra gli alberi.

## 7. Schermata di avvio

All'apertura l'app mostra la schermata **SIMON LEMON** per 6 secondi.
Toccare lo schermo per passare subito al menu.

### 7.1 Pulsante "Compra il libro"

1. Premere **Compra il libro** nella schermata di avvio.
2. Il telefono apre la pagina del libro nel browser: https://amzn.eu/d/0jldOF6u
3. Tornare all'app con il tasto Indietro.
4. Toccare lo schermo per entrare nel menu.

Nota: dopo la pressione del pulsante, la schermata di avvio non passa al menu da sola.
Il link è nella costante `BOOK_URL` del file `SplashActivity.kt`.

## 8. Impostazioni audio

Durante il gioco suona una barcarola: musica lenta e rilassante, senza percussioni.
L'app genera la musica sul telefono. L'app non usa file audio.
Il volume della musica è basso, per non coprire gli effetti sonori.

Simon pronuncia "Oh oh... scorreggio!" con la sintesi vocale del telefono.
Se la voce italiana non è installata, la frase compare solo nel fumetto.

Per attivare o disattivare musica e voce:
1. Premere **Impostazioni audio** nel menu.
2. Usare gli interruttori **Musica di sottofondo durante il gioco** e **Voce di Simon**.

## 9. Giocare

1. Premere **Gioca!**.
2. Ruotare il telefono in orizzontale.
3. Toccare lo schermo per iniziare.
4. Attendere il conto alla rovescia (3, 2, 1, VIA!).
5. Appoggiare il dito sullo schermo.
6. Trascinare il dito all'indietro, come una fionda. I puntini bianchi mostrano la traiettoria.
7. Rilasciare il dito per lanciare il limone.

### 9.1 Regole

- La partita dura 60 secondi.
- Ogni limone nel cesto vale 1 punto.
- Un limone che entra senza toccare il bordo è un tiro **PERFETTO**.
- Dopo ogni canestro, Simon esulta.
- Dopo ogni canestro, il cesto cambia posizione. Può stare a terra o su un piedistallo.
- Dopo 30 secondi, il cesto si muove avanti e indietro.
- Al massimo 3 limoni possono essere in volo contemporaneamente.

### 9.2 Limoni mangiati

- Un limone che cade a terra rimbalza e resta nel prato.
- Simon corre a prenderlo, lo raccoglie e lo mangia.
- La corsa alterna due fotogrammi (piede a terra e passo in volo). Il ritmo dei passi segue la distanza percorsa. A ogni appoggio si sente il passo e si alza un po' di polvere.
- Mentre Simon è lontano non può lanciare. Toccando lo schermo compare "Un attimo!".
- Dopo il limone Simon torna di corsa al suo posto.
- Simon mangia il limone, diventa verde per l'aspro e ingrassa: la pancia a righe cresce.
- Dopo il morso Simon si gira verso lo schermo e dice **"Oh oh... scorreggio!"** (fumetto e voce).
- Subito dopo fa un peto (**PRRRT!**) con una nuvoletta verdastra dal fondoschiena.
- In alto a destra, 3 limoni indicano i limoni mangiati.
- Al terzo limone mangiato compare l'avviso **ATTENTO!**.
- Al quarto limone mangiato Simon si gonfia, lampeggia di rosso ed esplode. Simon resta a terra stordito. La partita finisce.

### 9.3 Fine partita

L'app mostra:
- i limoni nel cesto;
- i lanci, la precisione e i tiri perfetti;
- i limoni mangiati;
- il record.

## 10. Struttura del progetto

| File | Funzione |
|---|---|
| `app/src/main/java/it/simonlemon/SimonLemonView.kt` | Gioco: lancio, cesto, Simon, punteggi |
| `app/src/main/java/it/simonlemon/SplashActivity.kt` | Schermata di avvio SIMON LEMON |
| `app/src/main/java/it/simonlemon/Sprites.kt` | Caricamento delle immagini del personaggio |
| `app/src/main/java/it/simonlemon/LemonArt.kt` | Limoni disegnati (alberi, schermata di avvio) |
| `app/src/main/java/it/simonlemon/HeroTitle.kt` | Titolo in stile fumetto |
| `tools/extract_sprites.py` | Ritaglio degli sprite dal mockup |
| `docs/index.html`, `docs/game.js` | Versione web del gioco |
| `docs/sw.js`, `docs/manifest.webmanifest` | Funzionamento senza connessione e installazione sulla Home |
| `app/src/main/java/it/simonlemon/Sfx.kt` | Effetti sonori sintetizzati (anche il peto) |
| `app/src/main/java/it/simonlemon/SimonVoice.kt` | Voce di Simon (sintesi vocale) |
| `app/src/main/java/it/simonlemon/Music.kt` | Musica di sottofondo sintetizzata |
| `app/src/main/java/it/simonlemon/Store.kt` | Salvataggio di impostazioni e record |
| `app/src/main/java/it/simonlemon/SettingsActivity.kt` | Impostazioni audio |
| `app/src/main/java/it/simonlemon/MainActivity.kt` | Menu principale e aggiornamenti |
| `app/src/main/java/it/simonlemon/Updater.kt` | Aggiornamento in app da GitHub |

## 11. Compilare in locale

1. Installare Android Studio o l'Android SDK (API 37) e Java 21.
2. Eseguire il comando `./gradlew assembleDebug`.
3. Prendere l'APK in `app/build/outputs/apk/debug/app-debug.apk`.

## 12. Privacy

- L'app non usa foto del telefono.
- L'app usa Internet solo per gli aggiornamenti (GitHub).
- La grafica del personaggio è pubblica nel repository e nell'APK.
