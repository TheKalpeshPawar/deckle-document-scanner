plugins {
    alias(libs.plugins.convention.cmp.feature)
}

compose.resources {
    packageOfResClass = "com.thekalpeshpawar.documentscanner.feature.library.resources"
}

kotlin {
    sourceSets {
        commonTest.dependencies {
            implementation(projects.core.drive)
        }
        commonMain.dependencies {
            implementation(projects.core.imageStorage)
            implementation(projects.core.imaging)
            implementation(projects.core.processing)
            implementation(projects.core.sync)
            implementation(libs.jetbrains.navigationevent.compose)
            implementation(libs.kotlinx.datetime)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}
