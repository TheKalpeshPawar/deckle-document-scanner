import java.util.Properties

plugins {
    alias(libs.plugins.convention.kmp.library)
    alias(libs.plugins.convention.kmp.integration.test)
}

/** The entries of `local.properties`, or none when the file does not exist. */
val localProperties: Provider<Properties> =
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText
        .map { text -> Properties().apply { load(text.reader()) } }
        .orElse(Properties())

/** The value of [name] from the environment or `local.properties`, or an empty text. */
fun credential(name: String): Provider<String> =
    providers.environmentVariable(name).orElse(localProperties.map { it.getProperty(name, "") })

/** Writes the Google client of the Desktop app to a resource file. */
val writeGoogleClient by tasks.registering(WriteProperties::class) {
    destinationFile = layout.buildDirectory.file("generated/googleClient/google-client.properties")
    property("id", credential("GOOGLE_DESKTOP_CLIENT_ID"))
    property("secret", credential("GOOGLE_DESKTOP_CLIENT_SECRET"))
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.model)
            api(projects.core.common)
            api(libs.okio)
            implementation(projects.core.datastore)
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity)
            implementation(libs.koin.android)
            implementation(libs.kotlinx.coroutines.play.services)
            implementation(libs.play.services.auth)
            implementation(libs.ktor.client.okhttp)
        }
        val desktopMain by getting {
            resources.srcDir(files(layout.buildDirectory.dir("generated/googleClient")).builtBy(writeGoogleClient))
            dependencies {
                implementation(libs.java.keyring)
                implementation(libs.ktor.client.okhttp)
            }
        }
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
        }
    }
}
