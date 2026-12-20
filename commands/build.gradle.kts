plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.google.devtools.ksp")
    alias(libs.plugins.kotest)
}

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
                api(project(":svd-html-core"))
                implementation(libs.kotlinx.coroutines.core)
            }
        }

        val webMain = create("webMain") {
            dependsOn(getByName("commonMain"))
            dependencies {
                api(project(":svd-html-core"))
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
                implementation(libs.kotlinx.coroutines.test)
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