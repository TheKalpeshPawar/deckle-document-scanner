plugins {
    alias(libs.plugins.convention.kmp.library)
    alias(libs.plugins.convention.kmp.integration.test)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.model)
            api(projects.core.imageStorage)
            implementation(projects.core.processing)
            implementation(libs.kotlinx.coroutines.core)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
        }
        commonTest.dependencies {
            implementation(libs.okio)
        }
        androidMain.dependencies {
            implementation(projects.core.imagingOpencv)
            implementation(libs.opencv.android)
        }
        val desktopMain by getting {
            dependencies {
                implementation(projects.core.imagingOpencv)
                implementation(libs.opencv.desktop)
            }
        }
    }
}
