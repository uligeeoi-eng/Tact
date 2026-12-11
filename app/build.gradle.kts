import com.android.build.api.artifact.SingleArtifact
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Base version. CI can replace it for one build with TAKT_VERSION (workflow input `version`).
// tools/resolve-version.sh reads this line, so keep the format `val appVersionName = "x.y.z"`.
val appVersionName = "1.0.0"

android {
    namespace = "com.takt.metronome"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.takt.metronome"
        minSdk = 26
        targetSdk = 36
        // Android installs an update only over an APK with a lower versionCode. CI passes the workflow run
        // number (always increasing); local builds keep 1.
        versionCode = providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.toIntOrNull() ?: 1
        versionName = providers.environmentVariable("TAKT_VERSION").orNull?.takeIf { it.isNotBlank() } ?: appVersionName
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    // Release signing comes from the environment only. Without it the release APK stays unsigned;
    // the debug key is never used as a substitute.
    val releaseKeystore = providers.environmentVariable("TAKT_KEYSTORE_FILE").orNull?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("TAKT_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("TAKT_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("TAKT_KEY_PASSWORD").orNull
            }
        }
    }

    buildTypes {
        release {
            // Maximum optimisation: R8 (full mode) shrinks, optimises and obfuscates the code,
            // resource shrinking removes everything unused.
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Only the two languages the app has: drops translations bundled inside libraries.
    androidResources {
        localeFilters += listOf("en", "uk")
    }

    // No "dependency metadata" blob in the APK, no licence/metadata junk.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.version",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json"
            )
        }
    }

    testOptions {
        unitTests { isReturnDefaultValues = true }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        // Remove the runtime null-check intrinsics that Kotlin inserts into every function.
        freeCompilerArgs.addAll(
            "-Xno-param-assertions",
            "-Xno-call-assertions",
            "-Xno-receiver-assertions"
        )
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    // Installs the baseline profiles that ship inside the Compose libraries (faster start-up).
    implementation(libs.androidx.profileinstaller)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)   // real org.json: android.jar stubs are not usable in JVM tests
}

// ───────────────────── Manifest permission whitelist ─────────────────────
// The merged manifest must contain exactly these permissions: a library that quietly adds one fails the build.
abstract class CheckManifestPermissionsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @get:Input
    abstract val required: SetProperty<String>

    /** Permissions that libraries add automatically; allowed but not required. */
    @get:Input
    abstract val tolerated: SetProperty<String>

    @TaskAction
    fun check() {
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(mergedManifest.get().asFile)
        val ns = "http://schemas.android.com/apk/res/android"
        val found = linkedSetOf<String>()
        for (tag in listOf("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m")) {
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val name = (nodes.item(i) as org.w3c.dom.Element).getAttributeNS(ns, "name")
                if (name.isNotEmpty()) found += name
            }
        }
        val extra = found - required.get() - tolerated.get()
        val missing = required.get() - found
        if (extra.isNotEmpty() || missing.isNotEmpty()) {
            throw GradleException(
                "Merged manifest permissions differ from the whitelist.\n" +
                    "  unexpected: $extra\n  missing: $missing"
            )
        }
    }
}

androidComponents {
    onVariants { variant ->
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        tasks.register<CheckManifestPermissionsTask>("check${cap}ManifestPermissions") {
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            required.set(
                listOf(
                    "android.permission.RECORD_AUDIO",
                    "android.permission.VIBRATE",
                    "android.permission.WAKE_LOCK",
                    "android.permission.FOREGROUND_SERVICE",
                    "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
                    "android.permission.POST_NOTIFICATIONS",
                )
            )
            // androidx.core >= 1.9 injects this (own, signature-level) permission into every app.
            tolerated.set(listOf("com.takt.metronome.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"))
        }
    }
}

tasks.register("checkManifestPermissions") {
    group = "verification"
    dependsOn(tasks.withType<CheckManifestPermissionsTask>())
}
tasks.named("check") { dependsOn("checkManifestPermissions") }
