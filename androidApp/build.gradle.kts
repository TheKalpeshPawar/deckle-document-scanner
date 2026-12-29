import java.util.Properties

plugins {
    alias(libs.plugins.convention.android.application.compose)
    alias(libs.plugins.convention.licences)
}

/** The entries of the properties file at [path], or none when it does not exist. */
fun propertiesAt(path: String): Properties = Properties().apply {
    providers.fileContents(rootProject.layout.projectDirectory.file(path)).asText.orNull?.let { load(it.reader()) }
}

/** The key store and passwords for the release, or null when `RELEASE_SIGNING_FILE` names no file. */
val releaseSigning: Properties? = providers.environmentVariable("RELEASE_SIGNING_FILE").orNull
    .let { it ?: propertiesAt("local.properties").getProperty("RELEASE_SIGNING_FILE") }
    ?.let(::propertiesAt)
    ?.takeIf { it.isNotEmpty() }

android {
    buildFeatures {
        buildConfig = true
    }
    defaultConfig {
        val sentryDsn = providers.gradleProperty("SENTRY_DSN")
            .orElse(providers.environmentVariable("SENTRY_DSN"))
            .orElse("")
        buildConfigField("String", "SENTRY_DSN", "\"${sentryDsn.get()}\"")
    }
    signingConfigs {
        releaseSigning?.let { signing ->
            create("release") {
                storeFile = file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
            ndk {
                abiFilters += "arm64-v8a"
            }
        }
    }
}

dependencies {
    implementation(projects.composeApp)
    implementation(projects.core.common)
    implementation(projects.core.data)
    implementation(projects.core.model)
    implementation(projects.core.ocr)
    implementation(projects.core.sync)
    implementation(projects.feature.conflict)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.splashscreen)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.sentry.android)
}

tasks.exportLicences {
    configuration = "releaseRuntimeClasspath"
    output = rootProject.layout.projectDirectory.file("feature/settings/src/androidMain/composeResources/files/licences.json")
}
