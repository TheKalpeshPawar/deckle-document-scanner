plugins {
    alias(libs.plugins.convention.kmp.library)
    alias(libs.plugins.convention.kmp.integration.test)
}

kotlin {
    extensions.configure<com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryExtension> {
        androidResources.enable = true
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.core.model)
            implementation(projects.core.data)
            implementation(projects.core.datastore)
            implementation(projects.core.drive)
            implementation(projects.core.export)
            implementation(projects.core.imageStorage)
            implementation(libs.kotlinx.coroutines.core)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.okio)
        }
        androidMain.dependencies {
            implementation(libs.androidx.work.runtime)
            implementation(libs.koin.android)
        }
        val desktopTest by getting {
            dependencies {
                implementation(projects.core.database)
                implementation(projects.core.imaging)
                implementation(projects.core.processing)
                implementation(libs.androidx.room3.runtime)
                implementation(libs.androidx.sqlite.bundled)
            }
        }
    }
}
