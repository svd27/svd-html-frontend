pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
    plugins {
        id("org.jetbrains.kotlin.multiplatform") version "2.5.0"
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }

    versionCatalogs {
        create("kotlinWrappers") {
            from("org.jetbrains.kotlin-wrappers:kotlin-wrappers-catalog:2026.9.1")
        }
    }
}

rootProject.name = "svd-html"
include(":svd-html-core", ":svd-html-components", ":svd-html-commands", ":svd-html-ballast", ":svd-html-lucide", ":svd-indexeddb", ":demo")
project(":svd-html-core").projectDir = file("core")
project(":svd-html-components").projectDir = file("components")
project(":svd-html-commands").projectDir = file("commands")
project(":svd-html-ballast").projectDir = file("ballast")
project(":svd-html-lucide").projectDir = file("lucide")
project(":svd-indexeddb").projectDir = file("indexdb")
project(":demo").projectDir = file("demo")