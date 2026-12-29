plugins {
    `kotlin-dsl`
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.androidx.room3.gradlePlugin)
    compileOnly(libs.compose.multiplatform.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("licences") {
            id = "documentscanner.licences"
            implementationClass = "LicencesConventionPlugin"
        }
        register("kmpLibrary") {
            id = "documentscanner.kmp.library"
            implementationClass = "KmpLibraryConventionPlugin"
        }
        register("cmpLibrary") {
            id = "documentscanner.cmp.library"
            implementationClass = "CmpLibraryConventionPlugin"
        }
        register("cmpFeature") {
            id = "documentscanner.cmp.feature"
            implementationClass = "CmpFeatureConventionPlugin"
        }
        register("cmpApplication") {
            id = "documentscanner.cmp.application"
            implementationClass = "CmpApplicationConventionPlugin"
        }
        register("androidApplicationCompose") {
            id = "documentscanner.android.application.compose"
            implementationClass = "AndroidApplicationComposeConventionPlugin"
        }
        register("kmpIntegrationTest") {
            id = "documentscanner.kmp.integration.test"
            implementationClass = "KmpIntegrationTestConventionPlugin"
        }
        register("room") {
            id = "documentscanner.room"
            implementationClass = "RoomConventionPlugin"
        }
        register("jvmLibrary") {
            id = "documentscanner.jvm.library"
            implementationClass = "JvmLibraryConventionPlugin"
        }
    }
}

kotlin {
    jvmToolchain(17)
}

tasks.validatePlugins {
    enableStricterValidation = true
    failOnWarning = true
}
