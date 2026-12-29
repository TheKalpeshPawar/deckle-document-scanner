plugins {
    alias(libs.plugins.convention.cmp.feature)
}

compose.resources {
    packageOfResClass = "com.thekalpeshpawar.documentscanner.feature.conflict.resources"
}

kotlin {
    sourceSets {
        commonTest.dependencies {
            implementation(projects.core.drive)
        }
        commonMain.dependencies {
            implementation(projects.core.sync)
            implementation(libs.kotlinx.datetime)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity)
        }
    }
}
