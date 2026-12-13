plugins {
    id("nl.littlerobots.version-catalog-update") version "1.1.2"
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.kotlinxSerialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

versionCatalogUpdate {
    keep {
        keepUnusedVersions.set(true)
    }
    versionSelector(nl.littlerobots.vcu.plugin.resolver.VersionSelectors.STABLE)
}
