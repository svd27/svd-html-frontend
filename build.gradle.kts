plugins {
    id("org.jetbrains.kotlin.multiplatform") apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.kotest) apply false
}

allprojects {
    group = "svd.html"
    version = "0.1.0-SNAPSHOT"
}