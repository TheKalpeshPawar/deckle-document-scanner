plugins {
    alias(libs.plugins.convention.cmp.feature)
}

compose.resources {
    packageOfResClass = "com.thekalpeshpawar.documentscanner.feature.crop.resources"
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.imageStorage)
            implementation(projects.core.imaging)
            implementation(projects.core.processing)
            implementation(libs.jetbrains.navigationevent.compose)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.okio)
            }
        }
    }
}
