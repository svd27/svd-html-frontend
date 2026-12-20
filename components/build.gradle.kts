plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.google.devtools.ksp")
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.kotest)
}

kotlin {
    js {
        browser()
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        val webMain = create("webMain") {
            dependsOn(getByName("commonMain"))
            dependencies {
                api(project(":svd-html-core"))
                implementation(libs.kotlinx.coroutines.core)
            }
        }

        getByName("jsMain") {
            dependsOn(webMain)
        }
        getByName("wasmJsMain") {
            dependsOn(webMain)
        }

        getByName("commonTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotest.framework.engine)
                implementation(libs.kotest.assertions.core)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.kotlinx.serialization.json)
            }
        }
    }
}