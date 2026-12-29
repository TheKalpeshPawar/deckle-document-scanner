plugins {
    alias(libs.plugins.convention.cmp.feature)
}

compose.resources {
    packageOfResClass = "com.thekalpeshpawar.documentscanner.feature.settings.resources"
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.sync)
            implementation(projects.core.drive)
            implementation(libs.kotlinx.datetime)
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}
