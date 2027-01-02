package eu.clearscan.app.info

import eu.clearscan.app.R

private val LibYuv = InfoLicense("BSD 3-Clause (libyuv)", R.raw.info_page_libyuv)
private val LibJpegTurbo = InfoLicense("IJG, BSD 3-Clause (libjpeg-turbo)", R.raw.info_page_libjpeg_turbo)
private val LibPng = InfoLicense("PNG Reference Library License (libpng)", R.raw.info_page_libpng)
private val LibTiff = InfoLicense("LibTIFF License", R.raw.info_page_libtiff)
private val LibWebp = InfoLicense("BSD 3-Clause (libwebp)", R.raw.info_page_libwebp)
private val OpenExr = InfoLicense("BSD 3-Clause (OpenEXR)", R.raw.info_page_openexr)
private val OpenJpeg = InfoLicense("BSD 2-Clause (OpenJPEG)", R.raw.info_page_openjpeg)
private val OpenCvParts = InfoLicense("BSD, MIT, ISC (OpenCV)", R.raw.info_page_opencv_parts)
private val Checker = InfoLicense("MIT (Checker Framework)", R.raw.info_page_checker)

/** What the shared info page (InfoScreen.kt) shows about this app. */
val ThisApp = InfoApp(
    name = "clearscan",
    icon = R.drawable.ic_launcher_foreground,
    websiteLanguages = setOf(
        "en", "ar", "de", "es", "fr", "hi", "id", "it", "nl", "pl", "pt-br", "ru", "sl", "tr", "uk", "zh-hans", "zh-hant",
    ),
    // From `gradlew :app:dependencies --configuration releaseRuntimeClasspath`. What OpenCV contains is in its build
    // information ("3rdparty dependencies"), the license texts are from its repository, tag 4.14.0.
    libraries = listOf(
        InfoLibrary("OpenCV", Apache2),
        InfoLibrary("cpu_features, oneTBB, ADE, KleidiCV, FlatBuffers (OpenCV)", Apache2),
        InfoLibrary("libjpeg-turbo (OpenCV)", LibJpegTurbo),
        InfoLibrary("libpng (OpenCV)", LibPng),
        InfoLibrary("libtiff (OpenCV)", LibTiff),
        InfoLibrary("libwebp (OpenCV)", LibWebp),
        InfoLibrary("OpenEXR (OpenCV)", OpenExr),
        InfoLibrary("OpenJPEG (OpenCV)", OpenJpeg),
        InfoLibrary(
            "Carotene, FLANN, ITT API, KAZE, AKAZE, MSCR, Berkeley SoftFloat, Torch, Protocol Buffers, Quirc, " +
                "VAS Object Tracker (OpenCV)",
            OpenCvParts,
        ),
        InfoLibrary("Jetpack Compose, Material 3", Apache2),
        InfoLibrary("AndroidX CameraX, Media3", Apache2),
        InfoLibrary("libyuv (CameraX)", LibYuv),
        InfoLibrary(
            "AndroidX Activity, Annotation, AppCompat, Arch Core, Autofill, Collection, Concurrent, Core, CursorAdapter, " +
                "CustomView, DrawerLayout, Emoji2, ExifInterface, Fragment, Graphics, Interpolator, Lifecycle, Loader, " +
                "NavigationEvent, ProfileInstaller, SavedState, Startup, Tracing, VectorDrawable, VersionedParcelable, " +
                "ViewPager, Window",
            Apache2,
        ),
        InfoLibrary("Google Play services", InfoLicense("Android Software Development Kit License", null)),
        InfoLibrary("Kotlin Standard Library", Apache2),
        InfoLibrary("kotlinx.atomicfu, kotlinx.coroutines, kotlinx.serialization", Apache2),
        InfoLibrary("JetBrains Annotations", Apache2),
        InfoLibrary("Guava, AutoValue, Dagger, Error Prone, J2ObjC, JSR 305 Annotations", Apache2),
        InfoLibrary("Jakarta Inject, Javax Inject, JSpecify", Apache2),
        InfoLibrary("Checker Framework Annotations", Checker),
    ),
)
