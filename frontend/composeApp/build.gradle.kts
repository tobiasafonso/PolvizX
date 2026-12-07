import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
    kotlin("native.cocoapods") // <--- AÑADE ESTO
    kotlin("plugin.serialization") version "2.3.0" // (Usa la misma versión que tu plugin de Kotlin)
}

kotlin {
    androidLibrary {
        namespace = "com.example.stancetrees.library"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    cocoapods {
        summary = "StanceTrees Shared Module"
        homepage = "Link"
        version = "1.0"
        ios.deploymentTarget = "16.0" // O la versión que uses

        // El nombre del framework que genera Kotlin
        framework {
            baseName = "ComposeApp"
            isStatic = true // Recomendado para evitar problemas de linkeo dinámico
        }

        // --- LA SOLUCIÓN MÁGICA ---
        // Tienes que declarar explícitamente los Pods de Firebase aquí.
        // Esto hace que Gradle descargue 'FBLPromises' y los otros frameworks necesarios.

        // Opción A: Si usas Firebase Auth
        pod("FirebaseAuth") {
            version = "10.29.0" // Usa una versión compatible con tu GitLive (ej. 10.x)
            extraOpts += listOf("-compiler-option", "-fmodules")
        }


        // A veces FBLPromises se pone rebelde y hay que forzarlo (opcional, prueba primero solo con Auth)
        // pod("FirebaseCore") { version = "10.29.0" }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    jvm()

    js {
        browser()
        binaries.executable()
    }


    sourceSets {
        commonMain.dependencies {
            implementation("dev.gitlive:firebase-auth:2.4.0")
            implementation("dev.gitlive:firebase-common:2.4.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            implementation("io.ktor:ktor-client-core:3.3.3")
            implementation("io.ktor:ktor-client-content-negotiation:3.3.3")
            implementation("io.ktor:ktor-serialization-kotlinx-json:3.3.3")
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation("io.github.vinceglb:filekit-compose:0.8.8")
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(projects.shared)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        androidMain.dependencies {
            // Firebase BOM needed for transitive deps from dev.gitlive:firebase-auth-android
            implementation(project.dependencies.platform("com.google.firebase:firebase-bom:33.1.2"))
            implementation("com.google.firebase:firebase-auth")
            implementation("com.google.firebase:firebase-common")
            implementation("io.ktor:ktor-client-okhttp:3.3.3")
            implementation(libs.compose.webview)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutinesSwing)
            implementation("io.ktor:ktor-client-cio:3.3.3")
            // --- CAMBIO CRÍTICO: FORZAMOS LA VERSIÓN JVM Y BLOQUEAMOS ANDROID ---
            implementation("dev.gitlive:firebase-auth:2.4.0") {
                exclude(group = "dev.gitlive", module = "firebase-auth-android")
            }
            implementation("dev.gitlive:firebase-common:2.4.0") {
                exclude(group = "dev.gitlive", module = "firebase-common-android")
            }
            // Agregamos la implementación pura de JVM por si acaso
            implementation("dev.gitlive:firebase-auth-jvm:2.4.0")
            implementation(projects.shared) {
                exclude(group = "dev.gitlive", module = "firebase-auth-android")
                exclude(group = "dev.gitlive", module = "firebase-common-android")
            }
            implementation("io.github.kdroidfilter:composewebview:1.0.0-beta-02")
        }
        jsMain.dependencies{
            implementation(compose.runtime)
            implementation(compose.html.core)
            implementation(compose.html.svg)
            implementation("io.ktor:ktor-client-js:3.3.3")
            implementation("dev.gitlive:firebase-auth:2.4.0")
        }
        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:3.3.3")
            implementation(libs.compose.webview)
        }
    }
}

dependencies {
    androidRuntimeClasspath(compose.uiTooling)
}

compose.desktop {
    application {
        mainClass = "com.example.stancetrees.MainKt"
        jvmArgs.addAll(listOf(
            "--add-opens=java.desktop/sun.awt=ALL-UNNAMED",
            "--add-opens=java.desktop/java.awt.peer=ALL-UNNAMED",
            "--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED",
            "--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED",
            "--enable-native-access=ALL-UNNAMED"
        ))

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.example.stancetrees"
            packageVersion = "1.0.0"
        }
    }
}

configurations.all {
    // Si la configuración es de escritorio o JVM...
    if (name.contains("desktop", ignoreCase = true) || name.contains("jvm", ignoreCase = true)) {
        resolutionStrategy {
            // 👊 FUERZA BRUTA: Usamos librerías JVM sí o sí
            force("dev.gitlive:firebase-auth-jvm:2.4.0")
            force("dev.gitlive:firebase-common-jvm:2.4.0")

            // ✂️ TIJERAS: Cortamos cualquier rastro de Android que el plugin intente meter
            exclude(group = "com.google.firebase", module = "firebase-common")
            exclude(group = "com.google.android.gms")
            exclude(group = "dev.gitlive", module = "firebase-auth-android")
        }
    }
}