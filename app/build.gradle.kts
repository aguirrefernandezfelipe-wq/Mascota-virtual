plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// La clave de firma está cifrada en app/mascota.keystore.
// Su contraseña vive solo en el secreto KEYSTORE_PASS de GitHub (nunca en el código).
val keystorePass: String? = System.getenv("KEYSTORE_PASS")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.mascota.virtual"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.mascota.virtual"
        minSdk = 28
        targetSdk = 34
        versionCode = 1
        versionName = "0.1"
    }
    signingConfigs {
        if (keystorePass != null) {
            create("mascota") {
                storeFile = file("mascota.keystore")
                storePassword = keystorePass
                keyAlias = "mascota"
                keyPassword = keystorePass
            }
        }
    }
    buildTypes {
        debug {
            // Firma fija: cada versión nueva se instala encima de la anterior
            if (keystorePass != null) signingConfig = signingConfigs.getByName("mascota")
        }
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    // Detección de caras en el celular (gratis; el modelo lo entrega Google Play Services)
    implementation("com.google.android.gms:play-services-mlkit-face-detection:17.1.0")
    // Quitar el fondo de fotos de cuerpo completo (gratis, en el celular)
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    // Detectar cuando vas en vehículo (gratis, en el celular)
    implementation("com.google.android.gms:play-services-location:21.3.0")
}
