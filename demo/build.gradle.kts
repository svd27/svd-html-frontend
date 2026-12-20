plugins {
    id("org.jetbrains.kotlin.multiplatform") version "2.5.0"
    id("dev.opensavvy.vite.kotlin") version "0.9.4"
}

kotlin {
    js {
        browser()
        binaries.executable()
        useEsModules()
    }

    sourceSets {
        getByName("jsMain") {
            dependencies {
                if (rootProject.findProject(":svd-html-core") != null) {
                    implementation(project(":svd-html-core"))
                    implementation(project(":svd-html-components"))
                } else {
                    implementation("svd.html:svd-html-core:0.1.0-SNAPSHOT")
                    implementation("svd.html:svd-html-components:0.1.0-SNAPSHOT")
                }
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            }
        }
    }
}