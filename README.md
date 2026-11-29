# FlipWork

FlipWork è un flipper per Android.
Il tavolo mostra le foto dei colleghi.
Il ledwall mostra le frasi ironiche dei colleghi.

## 1. Requisiti

- Android 7.0 (API 24) o successivo.
- Telefono in orientamento verticale.

## 2. Ottenere l'APK

GitHub Actions compila l'APK a ogni push.

1. Aprire la scheda **Actions** del repository su GitHub.
2. Selezionare l'ultima esecuzione di **Build APK** con esito verde.
3. Scaricare l'artefatto **FlipWork-apk** (file ZIP).
4. Estrarre il file `app-debug.apk` dal file ZIP.

## 3. Installare l'app

1. Copiare il file `app-debug.apk` sul telefono.
2. Aprire il file `app-debug.apk` sul telefono.
3. Autorizzare l'installazione da origini sconosciute, se Android la richiede.
4. Premere **Installa**.

### 3.1 Errore "App non installata"

1. Controllare la versione di Android: **Impostazioni > Info sul telefono > Versione Android**. La versione minima è 7.0.
2. Disinstallare una versione precedente di FlipWork, se presente.
3. Scaricare di nuovo il file ZIP. Un download interrotto produce un APK danneggiato.
4. Estrarre il file `app-debug.apk` dal file ZIP. Non aprire direttamente il file ZIP.
5. Se compare un avviso di Google Play Protect, premere **Maggiori dettagli** e poi **Installa comunque**.

## 4. Aggiungere le foto dei colleghi

1. Aprire l'app.
2. Premere **Foto e frasi dei colleghi**.
3. Premere **+ Aggiungi foto**.
4. Selezionare una o più foto.
5. Scrivere il nome del collega per ogni foto.
6. Premere **OK**.

Ogni foto diventa uno sfondo del tavolo.
Le foto compaiono anche sui tre bumper.

### 4.1 Gestire una foto

1. Toccare la miniatura della foto.
2. Selezionare una delle opzioni:
   - **Usa come sfondo iniziale**: la partita inizia con questa foto. La stella (★) indica la foto scelta.
   - **Rinomina**: cambia il nome del collega.
   - **Elimina**: rimuove la foto dall'app.

### 4.2 Cambiare lo sfondo a ogni pallina

- Attivare l'interruttore **Cambia sfondo a ogni pallina** per usare una foto diversa a ogni pallina.
- Disattivare l'interruttore per tenere lo stesso sfondo per tutta la partita.

## 5. Aggiungere le frasi del ledwall

1. Scrivere il nome dell'autore nel campo **Autore**.
2. Scrivere la frase nel campo **Frase ironica**.
3. Premere **+ Aggiungi frase**.

Nota: scrivere l'autore con lo stesso nome usato per la foto.
In questo caso la frase compare quando la pallina colpisce il bumper con la foto di quel collega.

### 5.1 Modificare o eliminare una frase

1. Toccare la frase nell'elenco.
2. Premere **Modifica** o **Elimina**.

### 5.2 Ripristinare le frasi di esempio

1. Premere **Ripristina frasi di esempio**.
2. Premere **Ripristina** per confermare.

## 6. Giocare

1. Premere **Gioca**.
2. Tenere premuto lo schermo per caricare il lanciatore. La barra a destra indica la potenza.
3. Rilasciare lo schermo per lanciare la pallina.
4. Toccare la metà sinistra dello schermo per azionare il flipper sinistro.
5. Toccare la metà destra dello schermo per azionare il flipper destro.

### 6.1 Punteggi

| Elemento | Punti |
|---|---|
| Slingshot (triangoli rosa) | 10 |
| Bumper (cerchi con foto) | 100 |
| Rollover (luci verdi in alto) | 250 – 500 |
| Tre rollover accesi | 5.000 |

### 6.2 Regole

- Ogni partita ha 3 palline.
- **Ball save**: per 8 secondi dopo il lancio la pallina persa torna nel lanciatore.
- Il ledwall mostra punteggio e numero della pallina (P1, P2, P3).
- A fine partita, toccare lo schermo per iniziare una nuova partita.

## 7. Struttura del progetto

| File | Funzione |
|---|---|
| `app/src/main/java/it/flipwork/PinballView.kt` | Tavolo, fisica, flipper, punteggi |
| `app/src/main/java/it/flipwork/LedMatrix.kt` | Ledwall a matrice di punti |
| `app/src/main/java/it/flipwork/Store.kt` | Salvataggio di foto, frasi e record |
| `app/src/main/java/it/flipwork/SettingsActivity.kt` | Schermata foto e frasi |
| `app/src/main/java/it/flipwork/MainActivity.kt` | Menu principale |
| `app/src/main/java/it/flipwork/GameActivity.kt` | Schermata di gioco |

## 8. Compilare in locale

1. Installare Android Studio o l'Android SDK (API 34).
2. Eseguire il comando `./gradlew assembleDebug`.
3. Prendere l'APK in `app/build/outputs/apk/debug/app-debug.apk`.

## 9. Privacy

Le foto e le frasi restano solo sul telefono.
L'app non usa Internet.
Chiedere il consenso ai colleghi prima di usare le loro foto.
