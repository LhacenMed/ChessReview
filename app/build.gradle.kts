import com.android.build.api.variant.impl.VariantOutputImpl
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

sealed class Version(
    open val versionMajor: Int,
    val versionMinor: Int,
    val versionPatch: Int,
    val versionBuild: Int = 0,
) {
    abstract fun toVersionName(): String

    /**
     * A code higher than every earlier release's, whatever changed - Android installs no lower one over
     * it. Major, minor and patch come first, then the stage
     * (alpha < beta < rc < stable, so 1.0.0 outranks 1.0.0-rc.3), then the pre-release build, which
     * must stay under 200. The last digit is left free for an offset per processor.
     */
    fun toVersionCode(): Int {
        val stage = when (this) {
            is Alpha -> 100
            is Beta -> 300
            is ReleaseCandidate -> 500
            is Stable -> 900
        }
        return (((versionMajor * 100 + versionMinor) * 100 + versionPatch) * 1000 + stage + versionBuild) * 10
    }

    class Alpha(
        versionMajor: Int, versionMinor: Int, versionPatch: Int, versionBuild: Int,
    ) : Version(versionMajor, versionMinor, versionPatch, versionBuild) {
        override fun toVersionName() = "$versionMajor.$versionMinor.$versionPatch-alpha.$versionBuild"
    }

    class Beta(
        versionMajor: Int, versionMinor: Int, versionPatch: Int, versionBuild: Int,
    ) : Version(versionMajor, versionMinor, versionPatch, versionBuild) {
        override fun toVersionName() = "$versionMajor.$versionMinor.$versionPatch-beta.$versionBuild"
    }

    class Stable(
        versionMajor: Int, versionMinor: Int, versionPatch: Int,
    ) : Version(versionMajor, versionMinor, versionPatch) {
        override fun toVersionName() = "$versionMajor.$versionMinor.$versionPatch"
    }

    class ReleaseCandidate(
        versionMajor: Int, versionMinor: Int, versionPatch: Int, versionBuild: Int,
    ) : Version(versionMajor, versionMinor, versionPatch, versionBuild) {
        override fun toVersionName() = "$versionMajor.$versionMinor.$versionPatch-rc.$versionBuild"
    }
}

/** The last stable release - written by the release pipeline, and what a local build is versioned as. */
val lastStableVersion: Version = Version.Stable(
    versionMajor = 1,
    versionMinor = 1,
    versionPatch = 0,
)

/**
 * The version this build is: the one the release pipelines pass as `-Pchessreview.version=1.6.0-beta.2` - worked out
 * from the repository's release tags, see scripts/lib/version.sh - or the last stable release otherwise.
 */
val currentVersion: Version = providers.gradleProperty("chessreview.version").orNull
    ?.let { name ->
        val match = requireNotNull(Regex("""(\d+)\.(\d+)\.(\d+)(?:-(alpha|beta|rc)\.(\d+))?""").matchEntire(name)) {
            "chessreview.version must look like 1.6.0 or 1.6.0-beta.2, not $name"
        }
        val (major, minor, patch, stage, build) = match.destructured
        when (stage) {
            "alpha" -> Version.Alpha(major.toInt(), minor.toInt(), patch.toInt(), build.toInt())
            "beta" -> Version.Beta(major.toInt(), minor.toInt(), patch.toInt(), build.toInt())
            "rc" -> Version.ReleaseCandidate(major.toInt(), minor.toInt(), patch.toInt(), build.toInt())
            else -> Version.Stable(major.toInt(), minor.toInt(), patch.toInt())
        }
    }
    ?: lastStableVersion

android {
    namespace = "com.lhacenmed.chessreview"
    compileSdk { version = release(37) { minorApiLevel = 2 } } // what Compose 1.13 asks for

    defaultConfig {
        applicationId = "com.lhacenmed.chessreview"
        minSdk = 29 // the Stockfish build needs Android 10
        targetSdk = 36
        versionCode = currentVersion.toVersionCode()
        versionName = currentVersion.toVersionName()
        ndk { abiFilters += "arm64-v8a" } // the only Stockfish build bundled
    }

    // The release key lives outside version control: keystore.properties and release.jks in the project folder.
    val keystore = rootProject.file("keystore.properties").takeIf { it.exists() }
        ?.let { file -> Properties().apply { file.inputStream().use { load(it) } } }
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = rootProject.file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug" // beside the released app
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") // without the key, the APK is not signed
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        // Stockfish is an executable, not a library: it is only run from where Android installs native files.
        jniLibs.useLegacyPackaging = true
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { (it as? VariantOutputImpl)?.outputFileName?.set("chessreview-${currentVersion.toVersionName()}-${variant.name}.apk") }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.chesslib)
    testImplementation(libs.junit)
    testImplementation(libs.json) // Android's own is not there in unit tests
}
