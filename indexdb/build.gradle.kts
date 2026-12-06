plugins {
    id("org.jetbrains.kotlin.multiplatform")
    alias(libs.plugins.ksp)
    id("io.kotest")
}

// Own coordinates, independent of the svd.html group: designed for later
// standalone publication (see goals.md).
group = "svd.indexeddb"

kotlin {
    jvm()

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
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.serialization.json)
            }
        }

        val webMain = create("webMain") {
            dependsOn(getByName("commonMain"))
            dependencies {
                api(kotlinWrappers.browser)
            }
        }

        val webTest = create("webTest") {
            dependsOn(getByName("commonTest"))
            dependencies {
                implementation(kotlinWrappers.browser)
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
            }
        }

        getByName("jsTest") {
            dependsOn(webTest)
            dependencies {
                implementation(libs.kotlinx.coroutines.test)
            }
        }

        getByName("wasmJsTest") {
            dependsOn(webTest)
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotest.framework.engine)
                implementation(libs.kotest.assertions.core)
            }
        }

        getByName("jvmTest") {
            dependencies {
                implementation(libs.kotest.runner.junit5)
            }
        }
    }
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    useJUnitPlatform()
}
