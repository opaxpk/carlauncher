plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "pt.hugo.carlauncher"
    compileSdk = 35

    defaultConfig {
        applicationId = "pt.hugo.carlauncher"
        minSdk = 24
        // O rádio é Android 10 (API 29). Manter o alvo em 29 evita limites de apps mais recentes.
        targetSdk = 29
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        // O rádio é ARM: deixar de fora as bibliotecas x86 do reconhecimento de voz poupa uns 20 MB.
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
    }

    signingConfigs {
        create("car") {
            // Chave fixa para o rádio aceitar atualizações por cima. Não protege nada sensível.
            storeFile = file("carlauncher.jks")
            storePassword = "carlauncher"
            keyAlias = "carlauncher"
            keyPassword = "carlauncher"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("car")
        }
        debug {
            signingConfig = signingConfigs.getByName("car")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    // Só para desenhar o QR code do endereço de partilha por Wi-Fi.
    implementation("com.google.zxing:core:3.5.3")
}

dependencies {
    // Mapa OpenStreetMap dentro do launcher (sem chave de API).
    implementation("org.osmdroid:osmdroid-android:6.1.20")
}

android.testOptions.unitTests.isIncludeAndroidResources = true

dependencies {
    // Só para tirar capturas dos ecrãs no GitHub (Robolectric com gráficos nativos).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.test:core:1.6.1")
}

dependencies {
    // "Oi Mercedes": reconhecimento de voz em português sem internet.
    implementation("com.alphacephei:vosk-android:0.3.75")
}
