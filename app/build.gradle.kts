plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Numero di versione: in GitHub Actions e' il numero progressivo della compilazione.
// Ogni compilazione ha quindi un numero piu' alto della precedente (serve all'aggiornamento in app).
val buildNumber: Int = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "it.simonlemon"
    compileSdk = 34

    defaultConfig {
        applicationId = "it.simonlemon"
        minSdk = 24
        targetSdk = 34
        versionCode = buildNumber
        versionName = "4.0.$buildNumber"
        // Repository GitHub da cui l'app scarica gli aggiornamenti (Release pubbliche).
        buildConfigField("String", "UPDATE_REPO", "\"robertobissoli-star/FlipWork\"")
    }

    // Chiave di firma fissa: tutte le versioni hanno la stessa firma,
    // quindi Android accetta l'installazione di una versione sopra l'altra.
    // Chiave e password arrivano da variabili d'ambiente (in GitHub: dai Secrets del repository).
    // Senza variabili si usa la chiave di debug standard (solo per prove locali).
    val keystorePath = System.getenv("SIGNING_KEYSTORE_FILE")
    val keystorePassword = System.getenv("SIGNING_PASSWORD")
    if (!keystorePath.isNullOrBlank() && !keystorePassword.isNullOrBlank()) {
        signingConfigs {
            getByName("debug") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = "flipwork"
                keyPassword = keystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures {
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
