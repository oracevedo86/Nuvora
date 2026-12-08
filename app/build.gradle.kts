plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Android simulado que usa Robolectric. Se resuelve con Gradle (caché y reintentos)
// en lugar de dejar que Robolectric lo descargue durante las pruebas, y las pruebas
// se ejecutan en modo offline: así son reproducibles y no dependen de Maven Central
// en mitad de la ejecución. La versión corresponde a Robolectric 4.13 + SDK 34.
val robolectricRuntime: Configuration by configurations.creating
dependencies {
    robolectricRuntime("org.robolectric:android-all-instrumented:14-robolectric-10818077-i6")
}
val copyRobolectricRuntime by tasks.registering(Copy::class) {
    from(robolectricRuntime)
    into(layout.buildDirectory.dir("robolectric-deps"))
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
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

    // Pruebas instrumentadas: instalar con los permisos concedidos (Android 8 y 9 necesitan
    // escribir en Pictures). Sólo afecta a instalaciones con Gradle/adb, no a la distribución.
    installation {
        installOptions.add("-g")
    }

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
                // Capturas de la interfaz (HslPanelLayoutTest).
                test.systemProperty(
                    "nuvora.uiScreens",
                    layout.buildDirectory.dir("ui-screens").get().asFile.absolutePath
                )
                test.dependsOn(copyRobolectricRuntime)
                test.systemProperty("robolectric.offline", "true")
                test.systemProperty(
                    "robolectric.dependency.dir",
                    layout.buildDirectory.dir("robolectric-deps").get().asFile.absolutePath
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
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Pruebas en la JVM. Robolectric con gráficos nativos ejecuta el motor real
    // (Bitmap, Matrix, BitmapFactory, ExifInterface) sin emulador.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    // Pruebas de la interfaz en la JVM (Robolectric): distribución y capturas de la Mezcla HSL.
    testImplementation(platform("androidx.compose:compose-bom:2024.06.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")

    // Pruebas instrumentadas (emulador o dispositivo): exportación real y memoria.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("junit:junit:4.13.2")
}
