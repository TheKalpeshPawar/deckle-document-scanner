plugins {
    alias(libs.plugins.convention.cmp.library)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.thekalpeshpawar.documentscanner.core.ui.resources"
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.model)
            implementation(projects.core.designsystem)
            implementation(projects.core.drive)
            implementation(projects.core.imageStorage)
            implementation(projects.core.sync)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
        }
    }
}
