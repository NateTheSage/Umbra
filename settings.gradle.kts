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
        // Only for TouchImageView; removed once it is replaced (Phase 1, step 6).
        maven { url = uri("https://jitpack.io") }
    }
}

include(":app")
rootProject.name = "unReddit"
