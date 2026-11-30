# Simon Lemon

Simon Lemon è un gioco per Android in stile cartone animato.
Il giocatore lancia i limoni nel cesto per 60 secondi.
Ogni limone fuori dal cesto lo mangia Simon. Simon ingrassa.
Se Simon mangia più di 3 limoni, esplode e la partita finisce.

## 1. Requisiti

- Android 7.0 (API 24) o successivo.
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

## 6. Schermata di avvio

All'apertura l'app mostra la schermata **SIMON LEMON** per 2,8 secondi.
Toccare lo schermo per passare subito al menu.

Per usare un'immagine personalizzata:
1. Salvare l'immagine come `app/src/main/res/drawable/splash_art.png` (oppure `.jpg`).
2. Eseguire il push. La schermata mostra l'immagine sotto il titolo.

## 7. Volto di Simon

1. Premere **Volto e frasi di Simon**.
2. Premere **Scegli foto del volto**.
3. Selezionare una foto dalla galleria.
4. Toccare il volto nella foto.
5. Attendere l'anteprima.

Il volto è disegnato in stile cartone animato.
Per usare la foto originale, disattivare **Volto in stile cartone animato**.
Senza foto, Simon ha un volto cartoon predefinito.

## 8. Frasi di Simon

Simon dice una frase nel fumetto quando mangia un limone.

1. Scrivere la frase nel campo **Nuova frase**.
2. Premere **+ Aggiungi frase**.

Per modificare o eliminare una frase, toccarla nell'elenco.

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
- Dopo ogni canestro, il cesto cambia posizione. Può stare a terra o su un piedistallo.
- Dopo 30 secondi, il cesto si muove avanti e indietro.
- Al massimo 3 limoni possono essere in volo contemporaneamente.

### 9.2 Limoni mangiati

- Un limone che cade a terra o esce dallo schermo vola nella bocca di Simon.
- Simon mangia il limone, fa una smorfia e ingrassa.
- In alto a destra, 3 limoni indicano i limoni mangiati.
- Al terzo limone mangiato compare l'avviso **ATTENTO!**.
- Al quarto limone mangiato Simon esplode. La partita finisce.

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
| `app/src/main/java/it/simonlemon/LemonArt.kt` | Disegno del limone |
| `app/src/main/java/it/simonlemon/HeroTitle.kt` | Titolo in stile fumetto |
| `app/src/main/java/it/simonlemon/Cartoonizer.kt` | Filtro cartoon e ritaglio del volto |
| `app/src/main/java/it/simonlemon/Sfx.kt` | Effetti sonori sintetizzati |
| `app/src/main/java/it/simonlemon/Store.kt` | Salvataggio di volto, frasi e record |
| `app/src/main/java/it/simonlemon/SettingsActivity.kt` | Schermata volto e frasi |
| `app/src/main/java/it/simonlemon/MainActivity.kt` | Menu principale e aggiornamenti |
| `app/src/main/java/it/simonlemon/Updater.kt` | Aggiornamento in app da GitHub |

## 11. Compilare in locale

1. Installare Android Studio o l'Android SDK (API 34).
2. Eseguire il comando `./gradlew assembleDebug`.
3. Prendere l'APK in `app/build/outputs/apk/debug/app-debug.apk`.

## 12. Privacy

- La foto del volto resta solo sul telefono.
- L'app usa Internet solo per gli aggiornamenti (GitHub).
- Chiedere il consenso alla persona prima di usare la sua foto.
