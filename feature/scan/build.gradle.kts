plugins {
    alias(libs.plugins.convention.cmp.feature)
}

compose.resources {
    packageOfResClass = "com.thekalpeshpawar.documentscanner.feature.scan.resources"
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.imageStorage)
            implementation(projects.core.imaging)
            implementation(projects.core.processing)
            implementation(libs.jetbrains.navigationevent.compose)
            implementation(libs.okio)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.camera.camera2)
            implementation(libs.androidx.camera.compose)
            implementation(libs.androidx.camera.lifecycle)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}
