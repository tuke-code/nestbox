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
        maven("https://jitpack.io") // libadb-android, sun-security-android
    }
}

rootProject.name = "nestbox"
include(":app")
include(":guest-net")
include(":guest-display")
include(":guest-net-stubs")
include(":testapps:hello")
include(":testapps:hello32")
include(":testapps:misbehave")
