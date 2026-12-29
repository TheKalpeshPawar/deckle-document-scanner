plugins {
    alias(libs.plugins.convention.cmp.feature)
}

compose.resources {
    packageOfResClass = "com.thekalpeshpawar.documentscanner.feature.export.resources"
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.export)
            implementation(projects.core.imageStorage)
            implementation(projects.core.imaging)
            implementation(projects.core.processing)
            implementation(libs.okio)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}
