package eu.cleardays.app.info

import eu.cleardays.app.R

/** Google's own terms; their text is only on the web. */
private val AndroidSdk = InfoLicense("Android Software Development Kit License", null)

/** What the shared info page (InfoScreen.kt) shows about this app. */
val ThisApp = InfoApp(
    name = "cleardays",
    icon = R.drawable.ic_launcher_foreground,
    websiteLanguages = setOf(
        "en", "ar", "de", "es", "fr", "hi", "id", "it", "nl", "pl", "pt-br", "ru", "sl", "tr", "uk", "zh-hans", "zh-hant",
    ),
    // From `gradlew :app:dependencies --configuration releaseRuntimeClasspath`.
    libraries = listOf(
        InfoLibrary("Jetpack Compose, Material 3", Apache2),
        InfoLibrary(
            "AndroidX Activity, Annotation, Arch Core, Autofill, Collection, Concurrent, Core, CustomView, DataStore, " +
                "Emoji2, Fragment, Graphics, Interpolator, Lifecycle, Loader, Navigation, NavigationEvent, " +
                "ProfileInstaller, Room, SavedState, SQLite, Startup, Tracing, VersionedParcelable, ViewPager, Window",
            Apache2,
        ),
        InfoLibrary("Kotlin Standard Library", Apache2),
        InfoLibrary("kotlinx.atomicfu, kotlinx.coroutines, kotlinx.serialization", Apache2),
        InfoLibrary("JetBrains Annotations", Apache2),
        InfoLibrary("Guava ListenableFuture", Apache2),
        InfoLibrary("JSpecify", Apache2),
        InfoLibrary("Okio", Apache2),
        InfoLibrary("Protocol Buffers (AndroidX DataStore)", Protobuf),
        InfoLibrary("Google Play services (Auth, Base, FIDO, Tasks)", AndroidSdk),
        InfoLibrary("Material Symbols", Apache2),
    ),
)
