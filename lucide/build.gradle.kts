plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.google.devtools.ksp")
    id("io.kotest")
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
        getByName("commonMain") {
            dependencies {
                api(project(":svd-html-core"))
            }
        }

        val webMain = create("webMain") {
            dependsOn(getByName("commonMain"))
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
            }
        }

        getByName("wasmJsTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotest.framework.engine)
                implementation(libs.kotest.assertions.core)
            }
        }
    }
}