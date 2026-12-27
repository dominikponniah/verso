pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // The Kotlin part of rustls-platform-verifier, which is published with the crate and not on Maven Central.
        // Its version is the one of `rustls-platform-verifier-android` in ../Cargo.lock (maven/README.md).
        maven {
            url = uri("maven")
            content { includeGroup("org.rustls") }
        }
    }
}
rootProject.name = "verso-android"
include(":app")
