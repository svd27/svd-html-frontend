pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

includeBuild("..") {
    dependencySubstitution {
        substitute(module("svd.html:svd-html-core")).using(project(":svd-html-core"))
        substitute(module("svd.html:svd-html-components")).using(project(":svd-html-components"))
    }
}

rootProject.name = "svd-html-demo"