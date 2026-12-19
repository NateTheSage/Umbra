object Config {
    // Kotlin package of the source code. Unchanged from upstream so that history and
    // future upstream patches stay easy to compare; it is not visible to users.
    const val namespace = "com.cosmos.unreddit"

    // Package name users and stores see. Never change it after the first public release:
    // Android treats a new ID as a different app, so existing installs could not update.
    const val applicationId = "io.github.natethesage.umbra"

    const val appName = "Umbra"

    // Shown on the About screen. Leave a value empty to hide its button.
    // Set sourceUrl to the repository (e.g. https://github.com/NateTheSage/umbra) once it
    // is public.
    const val sourceUrl = ""
    const val matrixUrl = ""
    const val contactEmail = ""

    // Android 7.0. Current AndroidX (Navigation 2.10) requires at least 24.
    const val minSdk = 24
    const val compileSdk = 37
    const val compileSdkMinor = 1
    // Android 16. Edge-to-edge (35) and predictive back (36) are handled; see Phase 1 in
    // docs/MODERNIZATION_PLAN.md.
    const val targetSdk = 36

    // Semantic versioning. versionCode = major * 10000 + minor * 100 + patch, so 3.0.0 is
    // 30000 and 3.1.2 is 30102 (minor and patch stay below 100).
    const val versionCode = 30000
    const val versionName = "3.0.0"
}
