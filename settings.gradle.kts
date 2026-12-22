// Maven Central answers HTTP 429 when several CI jobs (or cloud sessions) download at once, which turned main red for
// nothing. Google's official mirror serves the same files, so it is asked first; Central stays as the fallback.
pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "Sunrex"
include(":app")
