# Kappaman

Kappaman è un gioco per Android in stile cartone animato.
Il supereroe Kappaman vola in orizzontale sopra la città.
Kappaman spara ai mostri a forma di K e al loro capo, il Re K.
Il volto di Kappaman è una foto scelta dal giocatore.
Vince chi arriva a 600.000 punti.

## 1. La storia

Una nube d'inchiostro colpisce la città.
Le lettere K prendono vita e vogliono cancellare tutto.
Solo un eroe può fermarle: Kappaman.

## 2. Requisiti

- Android 7.0 (API 24) o successivo.
- Il gioco usa lo schermo in orizzontale. Il menu usa lo schermo in verticale.

## 3. Ottenere l'APK

GitHub Actions compila l'APK a ogni push e lo pubblica come Release.

1. Aprire la pagina https://github.com/robertobissoli-star/FlipWork/releases/latest
2. Scaricare il file **Kappaman.apk** dalla sezione **Assets**.

## 4. Installare l'app

1. Copiare il file `Kappaman.apk` sul telefono.
2. Aprire il file `Kappaman.apk` sul telefono.
3. Autorizzare l'installazione da origini sconosciute, se Android la richiede.
4. Premere **Installa**.

Nota: Kappaman è un'app nuova. Non sostituisce FlipWork. Per rimuovere FlipWork, disinstallarlo dal telefono.

### 4.1 Errore "App non installata"

1. Controllare la versione di Android: **Impostazioni > Info sul telefono > Versione Android**. La versione minima è 7.0.
2. Disinstallare una versione precedente di Kappaman, se presente.
3. Scaricare di nuovo il file. Un download interrotto produce un APK danneggiato.
4. Se compare un avviso di Google Play Protect, premere **Maggiori dettagli** e poi **Installa comunque**.

## 5. Configurare la chiave di firma (una sola volta)

Gli aggiornamenti in app richiedono una chiave di firma fissa.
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

## 6. Aggiornare l'app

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

## 7. Scegliere il volto di Kappaman

1. Aprire l'app.
2. Premere **Volto e frasi di Kappaman**.
3. Premere **Scegli foto del volto**.
4. Selezionare una foto dalla galleria.
5. Toccare il volto nella foto. La foto può contenere più persone.
6. Attendere l'anteprima del volto (fino a 2 secondi).

Per scegliere un'altra persona nella stessa foto, premere **Cambia volto nella stessa foto**.

### 7.1 Volto in stile cartone animato

L'app disegna il volto in stile cartone animato partendo dalla foto.
L'elaborazione avviene sul telefono.

L'app esegue questi passaggi:
1. Trova il viso più vicino al punto toccato e ritaglia un quadrato centrato sul viso.
2. Aumenta il contrasto.
3. Ingrandisce gli occhi (effetto caricatura).
4. Rende i colori uniformi a zone.
5. Riduce le sfumature a 4 livelli di luce.
6. Disegna i contorni neri.

Per usare la foto originale, disattivare l'interruttore **Volto in stile cartone animato**.
Senza foto, Kappaman ha un volto cartoon predefinito con mascherina rossa.

## 8. Frasi di Kappaman

Kappaman dice le frasi nel fumetto durante il volo.

1. Scrivere la frase nel campo **Nuova frase**.
2. Premere **+ Aggiungi frase**.

Per modificare o eliminare una frase:
1. Toccare la frase nell'elenco.
2. Premere **Modifica** o **Elimina**.

Per tornare alle frasi iniziali, premere **Ripristina frasi di esempio**.

## 9. Giocare

1. Premere **Vola!**.
2. Ruotare il telefono in orizzontale.
3. Toccare lo schermo per iniziare.
4. Trascinare il dito sullo schermo per muovere Kappaman.
5. Kappaman spara da solo con il pugno.
6. Evitare i mostri e i loro proiettili.

### 9.1 Mostri

| Mostro | Colore | Energia | Punti × livello |
|---|---|---|---|
| K semplice | Verde | 1 colpo | 100 |
| K ondeggiante | Viola | 2 colpi | 200 |
| K sparatore (dal livello 2) | Arancione | 4 colpi | 400 |
| Re K (ogni 45 secondi) | Rosso, con corona | 30 colpi o più | 5.000 |

### 9.2 Bonus

| Bonus | Simbolo | Effetto |
|---|---|---|
| Triplo raggio | Giallo "x3" | 3 raggi per 10 secondi |
| Scudo | Azzurro "S" | Blocca 1 colpo, dura 12 secondi |
| Vita | Rosso, cuore | +1 vita (massimo 5) |

### 9.3 Vittoria

- Il giocatore vince a **600.000 punti**. Kappaman salva la città.
- La barra rossa sotto il punteggio indica l'avanzamento verso 600.000.
- Alla vittoria, l'app mostra la schermata **HAI VINTO!** con i fuochi d'artificio.
- L'app salva il numero di vittorie e il tempo migliore.
- Tempo indicativo per vincere: da 5 a 7 minuti.

### 9.4 Regole

- Kappaman inizia con 3 vite.
- Un colpo o un contatto con un mostro toglie 1 vita.
- Dopo un colpo, Kappaman lampeggia: per 2 secondi non perde vite.
- Il livello aumenta ogni 30 secondi. I mostri diventano più veloci.
- Il Re K lascia sempre un cuore.
- A fine partita, toccare lo schermo per tornare alla schermata iniziale.

## 10. Struttura del progetto

| File | Funzione |
|---|---|
| `app/src/main/java/it/kappaman/KappamanView.kt` | Gioco, grafica cartoon, mostri, punteggi |
| `app/src/main/java/it/kappaman/HeroTitle.kt` | Titolo in stile fumetto di supereroi |
| `app/src/main/java/it/kappaman/Cartoonizer.kt` | Filtro cartoon e ritaglio del volto |
| `app/src/main/java/it/kappaman/Sfx.kt` | Effetti sonori sintetizzati |
| `app/src/main/java/it/kappaman/Store.kt` | Salvataggio di volto, frasi e record |
| `app/src/main/java/it/kappaman/SettingsActivity.kt` | Schermata volto e frasi |
| `app/src/main/java/it/kappaman/MainActivity.kt` | Menu principale e aggiornamenti |
| `app/src/main/java/it/kappaman/GameActivity.kt` | Schermata di gioco |
| `app/src/main/java/it/kappaman/Updater.kt` | Aggiornamento in app da GitHub |

## 11. Compilare in locale

1. Installare Android Studio o l'Android SDK (API 34).
2. Eseguire il comando `./gradlew assembleDebug`.
3. Prendere l'APK in `app/build/outputs/apk/debug/app-debug.apk`.

## 12. Privacy

- La foto del volto resta solo sul telefono. Il codice e le Release non contengono foto.
- L'app usa Internet solo per gli aggiornamenti (GitHub).
- Chiedere il consenso alla persona prima di usare la sua foto.
