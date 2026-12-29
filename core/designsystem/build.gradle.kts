plugins {
    alias(libs.plugins.convention.cmp.library)
}

compose.resources {
    packageOfResClass = "com.thekalpeshpawar.documentscanner.core.designsystem.resources"
}

kotlin {
    sourceSets {
        val desktopTest by getting {
            dependencies {
                implementation(kotlin("reflect"))
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    inputs.file(rootProject.file("docs/design/tokens.json"))
}
