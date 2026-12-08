import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.detekt)
}

// Load signing config from keystore.properties (local) or environment variables (CI)
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

val releaseStoreFile: File? = when {
    keystorePropertiesFile.exists() -> rootProject.file(keystoreProperties["storeFile"] as String)
    System.getenv("KEYSTORE_PATH") != null -> file(System.getenv("KEYSTORE_PATH")!!)
    else -> null
}
val releaseStorePassword: String? = keystoreProperties["storePassword"] as? String ?: System.getenv("KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = keystoreProperties["keyAlias"] as? String ?: System.getenv("KEY_ALIAS")
val releaseKeyPassword: String? = keystoreProperties["keyPassword"] as? String ?: System.getenv("KEY_PASSWORD")

android {
    namespace = "com.markreader"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.markreader"
        minSdk = 24
        targetSdk = 36
        versionCode = 11
        versionName = "1.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        // Lists the translated locales in the manifest, so Android 13+ offers a per-app language
        // in system settings. The default locale is named in res/resources.properties.
        generateLocaleConfig = true
    }

    signingConfigs {
        if (releaseStoreFile != null && releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // A separate package, so a debug build installs beside the released app
            // instead of replacing it.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (releaseStoreFile != null && releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    bundle {
        language {
            // The language picker can choose a language the device doesn't use. Play
            // installs only the device's languages from a split bundle, so keep every
            // translation in the base APK.
            enableSplit = false
        }
    }

    lint {
        // Suppressions and severities live in lint.xml so the IDE, the CLI and CI all read
        // the same policy. Warnings are not errors yet — see the note in that file.
        lintConfig = file("lint.xml")
    }

    testOptions {
        unitTests {
            // The JVM tests below cover logic that only touches Android types at
            // its edges; stubs returning defaults keep them from throwing there.
            isReturnDefaultValues = true
        }
    }

    dependenciesInfo {
        // Disables dependency metadata when building APKs (required for F-Droid reproducible builds)
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

detekt {
    config.setFrom("$rootDir/config/detekt/detekt.yml")
    // No baseline. There was one — the findings that predated the tool — and it is gone: the
    // rules now gate on zero for every file, not just the ones written since. Do not add one
    // back to land a change; fix the finding or state the exemption in detekt.yml.
    // Our config only overrides thresholds, so the rest of detekt's defaults still apply.
    buildUponDefaultConfig = true
    allRules = false
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = JavaVersion.VERSION_17.toString()
    reports {
        html.required.set(true)
        sarif.required.set(false)
        md.required.set(false)
        txt.required.set(false)
    }
}

configurations.all {
    resolutionStrategy {
        force("org.jetbrains:annotations:${libs.versions.jetbrainsAnnotations.get()}")
    }
    exclude(group = "org.jetbrains", module = "annotations-java5")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.google.material)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.webkit)

    implementation(libs.androidx.core.splashscreen)

    detektPlugins(libs.detekt.compose.rules)

    testImplementation(libs.junit)
}
