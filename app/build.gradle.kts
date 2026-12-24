import com.android.build.api.variant.impl.VariantOutputImpl
import groovy.json.JsonSlurper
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
    versionMinor = 6,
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
        val push = firebaseConfig()
        buildConfigField("String", "FIREBASE_APP_ID", "\"${push["appId"].orEmpty()}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${push["apiKey"].orEmpty()}\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${push["projectId"].orEmpty()}\"")
        buildConfigField("String", "FIREBASE_SENDER_ID", "\"${push["senderId"].orEmpty()}\"")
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

    buildFeatures {
        compose = true
        buildConfig = true // the Firebase config push is set up from
    }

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
        variant.outputs.forEach { (it as? VariantOutputImpl)?.outputFileName?.set("chessreview-${currentVersion.toVersionName()}-${variant.name}-arm64-v8a.apk") }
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
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.chesslib)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work.runtime)
    implementation(libs.firebase.messaging)
    implementation(libs.onnxruntime.android) // runs Maia-2, see engine/Maia.kt
    testImplementation(libs.junit)
    testImplementation(libs.json) // Android's own is not there in unit tests
}

/**
 * Push's Firebase config, read from the `google-services.json` the Firebase console gives, at the project's root - its
 * client for the release app, `com.lhacenmed.chessreview`. The file is Sona's project's, so it holds Sona's client too,
 * which is left alone. Without the file, or without a client for this app in it, a build has no push and finds updates
 * by checking alone.
 */
fun firebaseConfig(): Map<String, String> {
    val file = rootProject.file("google-services.json").takeIf { it.exists() } ?: return emptyMap()
    @Suppress("UNCHECKED_CAST")
    val json = JsonSlurper().parse(file) as Map<String, Any?>
    val project = json["project_info"] as Map<String, Any?>
    val client = (json["client"] as List<Map<String, Any?>>).firstOrNull {
        ((it["client_info"] as Map<*, *>)["android_client_info"] as Map<*, *>)["package_name"] == "com.lhacenmed.chessreview"
    } ?: return emptyMap()
    return mapOf(
        "appId" to (client["client_info"] as Map<*, *>)["mobilesdk_app_id"].toString(),
        "apiKey" to ((client["api_key"] as List<Map<*, *>>).first()["current_key"]).toString(),
        "projectId" to project["project_id"].toString(),
        "senderId" to project["project_number"].toString(),
    )
}
