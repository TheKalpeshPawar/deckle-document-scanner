plugins {
    alias(libs.plugins.convention.cmp.feature)
}

compose.resources {
    packageOfResClass = "com.thekalpeshpawar.documentscanner.feature.search.resources"
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.imageStorage)
            implementation(projects.core.imaging)
            implementation(projects.core.processing)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}
