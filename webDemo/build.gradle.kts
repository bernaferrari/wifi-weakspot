import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinxSerialization)
}

/**
 * The real WifiWeakspot app running in a browser. It compiles :composeApp's shared source
 * (every screen, view model, navigation, and the design system) unchanged; only the
 * platform services (Wi-Fi, permissions, storage, router) are simulated here.
 */
kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("wifiweakspot-demo")
        browser {
            commonWebpackConfig { outputFileName = "wifiweakspot-demo.js" }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain {
            kotlin.srcDir("../composeApp/src/main/kotlin")
            kotlin.srcDir("../demo-fixtures/src/main/kotlin")
            dependencies {
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.ui)
                implementation(libs.compose.material3)
                implementation(libs.materialKolor.material3)
                implementation(libs.kotlinx.serialization.core)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.compose.material.icons.extended.mp)
                implementation(libs.jetbrains.lifecycle.viewmodel.compose)
                implementation(libs.jetbrains.lifecycle.runtime.compose)
                implementation(libs.jetbrains.navigation3.ui)
                implementation(libs.jetbrains.lifecycle.viewmodel.navigation3)
                implementation(libs.koin.core)
                implementation(libs.koin.compose)
                implementation(libs.koin.compose.viewmodel)
                implementation(libs.androidx.room.common)
                implementation(libs.androidx.datastore.preferences.core)
                implementation(libs.kotlinx.datetime)
            }
        }
    }
}

dependencies {
    // Material 3 resolves newer Compose UI than the Compose plugin bundles by default.
    val skikoRuntime = variantOf(libs.skiko.wasm.js) { classifier("skiko-runtime") }
    configurations.matching { it.name == "COMPOSE_SKIKO_JS_WASM_RUNTIME" }.configureEach {
        dependencies.addLater(skikoRuntime)
    }
}
