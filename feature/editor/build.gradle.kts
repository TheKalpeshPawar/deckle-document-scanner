plugins {
    alias(libs.plugins.convention.cmp.feature)
}

compose.resources {
    packageOfResClass = "com.thekalpeshpawar.documentscanner.feature.editor.resources"
}

kotlin {
    sourceSets {
        commonTest.dependencies {
            implementation(projects.core.drive)
        }
        commonMain.dependencies {
            implementation(projects.core.imageStorage)
            implementation(projects.core.imaging)
            implementation(projects.core.sync)
            implementation(projects.core.processing)
            implementation(libs.jetbrains.navigationevent.compose)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}
