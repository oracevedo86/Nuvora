plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.minipicasa"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.minipicasa"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        versionName = "2.0-alpha.3.9"
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("NUVORA_KEYSTORE_PATH")
            val storePasswordValue = System.getenv("NUVORA_STORE_PASSWORD")
            val keyAliasValue = System.getenv("NUVORA_KEY_ALIAS")
            val keyPasswordValue = System.getenv("NUVORA_KEY_PASSWORD")

            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
            }
            if (!storePasswordValue.isNullOrBlank()) {
                storePassword = storePasswordValue
            }
            if (!keyAliasValue.isNullOrBlank()) {
                keyAlias = keyAliasValue
            }
            if (!keyPasswordValue.isNullOrBlank()) {
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // Imágenes de referencia: -Pnuvora.updateGoldens=true las regenera en build/golden-out.
                test.systemProperty(
                    "nuvora.updateGoldens",
                    (project.findProperty("nuvora.updateGoldens") ?: "false").toString()
                )
                test.systemProperty(
                    "nuvora.goldenOut",
                    layout.buildDirectory.dir("golden-out").get().asFile.absolutePath
                )
                test.systemProperty(
                    "nuvora.goldenDiff",
                    layout.buildDirectory.dir("golden-diff").get().asFile.absolutePath
                )
                test.maxHeapSize = "2g"
                test.testLogging {
                    events("failed", "skipped")
                    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                }
            }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Pruebas en la JVM. Robolectric con gráficos nativos ejecuta el motor real
    // (Bitmap, Matrix, BitmapFactory, ExifInterface) sin emulador.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
}
