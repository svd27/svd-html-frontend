import org.jetbrains.kotlin.gradle.dsl.KotlinJsCompile

plugins {
    id("org.jetbrains.kotlin.multiplatform") apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.kotest) apply false
}

allprojects {
    group = "svd.html"
    version = "0.1.0-SNAPSHOT"
}

subprojects {
    tasks.withType<KotlinJsCompile>().configureEach {
        compilerOptions {
            target = "es2020"
        }
    }
}