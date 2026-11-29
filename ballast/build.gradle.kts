plugins {
    id("org.jetbrains.kotlin.multiplatform")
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
                api(libs.ballast.core)
                api(libs.ballast.viewmodel)
            }
        }
    }
}