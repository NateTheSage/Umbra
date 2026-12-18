object Config {
    // Kotlin package of the source code. Unchanged from upstream so that history and
    // future upstream patches stay easy to compare; it is not visible to users.
    const val namespace = "com.cosmos.unreddit"

    // Package name users and stores see. Must differ from upstream ("com.cosmos.unreddit")
    // so this fork installs side by side with the original Stealth.
    // PLACEHOLDER: replace with the final ID before the first public release; changing it
    // afterwards makes existing installs unable to update.
    const val applicationId = "com.cosmos.unreddit.revived"

    const val appName = "Stealth Revived"

    // Shown on the About screen. Leave a value empty to hide its button.
    // PLACEHOLDER: set sourceUrl to this fork's repository once it exists.
    const val sourceUrl = ""
    const val matrixUrl = ""
    const val contactEmail = ""

    const val minSdk = 23
    const val compileSdk = 36
    const val targetSdk = 33

    // Continues upstream's sequence (upstream 2.3.1 = 23).
    const val versionCode = 24
    const val versionName = "2.3.1-r1"
}
