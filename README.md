# FlipWork

FlipWork – **Martella il collega!** è un gioco per Android in stile cartone animato.
Dai buchi del prato spuntano le facce dei colleghi.
Il giocatore colpisce le facce con un martello.
Il fumetto e il ledwall mostrano le frasi ironiche dei colleghi.

## 1. Requisiti

- Android 7.0 (API 24) o successivo.
- Telefono in orientamento verticale.

## 2. Ottenere l'APK

GitHub Actions compila l'APK a ogni push e lo pubblica come Release.

1. Aprire la pagina **Releases** del repository: https://github.com/robertobissoli-star/FlipWork/releases/latest
2. Scaricare il file **FlipWork.apk** dalla sezione **Assets**.

## 3. Installare l'app

1. Copiare il file `FlipWork.apk` sul telefono.
2. Aprire il file `FlipWork.apk` sul telefono.
3. Autorizzare l'installazione da origini sconosciute, se Android la richiede.
4. Premere **Installa**.

### 3.1 Errore "App non installata"

1. Controllare la versione di Android: **Impostazioni > Info sul telefono > Versione Android**. La versione minima è 7.0.
2. Disinstallare una versione precedente di FlipWork, se presente.
3. Scaricare di nuovo il file. Un download interrotto produce un APK danneggiato.
4. Se compare un avviso di Google Play Protect, premere **Maggiori dettagli** e poi **Installa comunque**.

## 3B. Configurare la chiave di firma (una sola volta)

Gli aggiornamenti richiedono una chiave di firma fissa.
La chiave è nei **Secrets** del repository. Non è nel codice.
Senza chiave, GitHub compila l'APK ma non pubblica la Release.

1. Aprire il file `signing-secrets.txt` ricevuto dallo sviluppatore.
2. Aprire su GitHub: **Settings > Secrets and variables > Actions**.
3. Premere **New repository secret**.
4. Scrivere il nome `SIGNING_KEYSTORE_BASE64`.
5. Incollare il testo lungo del file come valore.
6. Premere **Add secret**.
7. Ripetere i passi 3–6 con il nome `SIGNING_PASSWORD` e la password del file.
8. Aprire **Actions > Build APK** e premere **Run workflow**.

ATTENZIONE: conservare una copia di `signing-secrets.txt` in un luogo sicuro.
Senza questa chiave, le versioni future non si installano come aggiornamento.
Non pubblicare il file e non inviarlo per email.

## 3A. Aggiornare l'app

L'app controlla gli aggiornamenti a ogni avvio.
Se esiste una versione nuova, l'app mostra la finestra **Nuova versione disponibile**.

1. Premere **Aggiorna**.
2. Alla prima volta, Android chiede il permesso di installare app:
   1. Premere **Apri impostazioni**.
   2. Attivare **Consenti da questa fonte**.
   3. Tornare indietro e premere **Cerca aggiornamenti**.
3. Attendere il download.
4. Premere **Aggiorna** nella finestra di Android.

Per un controllo manuale, premere **Cerca aggiornamenti** nel menu principale.
Il numero di versione installata è in fondo al menu principale.

Note:
- L'app usa Internet solo per controllare e scaricare gli aggiornamenti.
- Foto, frasi e record restano dopo l'aggiornamento.
- Tutte le versioni dalla 2.2 hanno la stessa firma digitale. Le versioni precedenti hanno firme diverse: per passare alla 2.2, disinstallare una sola volta la versione precedente.

## 4. Aggiungere le facce dei colleghi

1. Aprire l'app.
2. Premere **Facce e frasi dei colleghi**.
3. Premere **+ Aggiungi foto**.
4. Selezionare una o più foto.
5. Scrivere il nome del collega per ogni foto.
6. Premere **OK**.

Ogni foto diventa una faccia che spunta da un buco.
Senza foto, dai buchi spunta una talpa cartoon.

### 4.1 Volti in stile cartone animato

L'app disegna ogni volto in stile cartone animato partendo dalla foto.
L'elaborazione avviene sul telefono. L'app non invia le foto a Internet.

L'app esegue questi passaggi:
1. Trova il viso nella foto e ritaglia un quadrato centrato sul viso.
2. Ingrandisce gli occhi (effetto caricatura).
3. Rende i colori uniformi a zone.
4. Riduce le sfumature a 5 livelli di luce e ravviva i colori.
5. Disegna i contorni neri.

Note:
- Ogni volto richiede fino a 1 secondo di elaborazione.
- La foto originale resta salvata. Il volto cartoon è un file separato.
- Se l'app non trova il viso, ritaglia il centro della foto. In questo caso usare una foto con il viso al centro.
- Per usare le foto originali, disattivare l'interruttore **Volti in stile cartone animato**.

### 4.2 Gestire una foto

1. Toccare la miniatura della foto.
2. Selezionare una delle opzioni:
   - **Rinomina**: cambia il nome del collega.
   - **Elimina**: rimuove la foto dall'app.

## 5. Aggiungere le frasi dei colleghi

1. Scrivere il nome dell'autore nel campo **Autore**.
2. Scrivere la frase nel campo **Frase ironica**.
3. Premere **+ Aggiungi frase**.

Le frasi compaiono nel fumetto sopra la faccia e sul ledwall.
Nota: scrivere l'autore con lo stesso nome usato per la foto.
In questo caso il collega dice le sue frasi nel fumetto.

### 5.1 Modificare o eliminare una frase

1. Toccare la frase nell'elenco.
2. Premere **Modifica** o **Elimina**.

### 5.2 Ripristinare le frasi di esempio

1. Premere **Ripristina frasi di esempio**.
2. Premere **Ripristina** per confermare.

## 6. Giocare

1. Premere **Gioca!**.
2. Toccare lo schermo per iniziare.
3. Attendere il conto alla rovescia (3, 2, 1).
4. Toccare ogni faccia che spunta da un buco. Il martello colpisce il punto toccato.
5. Continuare per 60 secondi. La barra sotto il ledwall indica il tempo residuo.

### 6.1 Punteggi

| Evento | Punti |
|---|---|
| Faccia colpita | 10 × moltiplicatore |
| Faccia dorata colpita | 50 × moltiplicatore |
| Colpo a vuoto | 0 |

### 6.2 Combo

- Ogni 5 colpi consecutivi il moltiplicatore aumenta di 1. Il valore massimo è 4.
- Una faccia che torna nel buco senza colpo azzera la combo.

### 6.3 Regole

- La partita dura 60 secondi.
- La velocità delle facce aumenta con il tempo.
- Da 1 a 3 facce possono essere fuori contemporaneamente.
- A fine partita, toccare lo schermo per iniziare una nuova partita.

## 7. Struttura del progetto

| File | Funzione |
|---|---|
| `app/src/main/java/it/flipwork/WhackView.kt` | Gioco, grafica cartoon, martello, punteggi |
| `app/src/main/java/it/flipwork/Sfx.kt` | Effetti sonori sintetizzati |
| `app/src/main/java/it/flipwork/Cartoonizer.kt` | Filtro cartoon per i volti |
| `app/src/main/java/it/flipwork/Updater.kt` | Aggiornamento in app da GitHub |
| `app/src/main/java/it/flipwork/LedMatrix.kt` | Ledwall a matrice di punti |
| `app/src/main/java/it/flipwork/Store.kt` | Salvataggio di foto, frasi e record |
| `app/src/main/java/it/flipwork/SettingsActivity.kt` | Schermata facce e frasi |
| `app/src/main/java/it/flipwork/MainActivity.kt` | Menu principale |
| `app/src/main/java/it/flipwork/GameActivity.kt` | Schermata di gioco |

## 8. Compilare in locale

1. Installare Android Studio o l'Android SDK (API 34).
2. Eseguire il comando `./gradlew assembleDebug`.
3. Prendere l'APK in `app/build/outputs/apk/debug/app-debug.apk`.

## 9. Privacy

Le foto e le frasi restano solo sul telefono.
L'app usa Internet solo per gli aggiornamenti (GitHub).
Chiedere il consenso ai colleghi prima di usare le loro foto.
