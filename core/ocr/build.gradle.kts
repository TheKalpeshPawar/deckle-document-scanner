plugins {
    alias(libs.plugins.convention.kmp.library)
    alias(libs.plugins.convention.kmp.integration.test)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.model)
            implementation(projects.core.data)
            implementation(projects.core.imageStorage)
            implementation(projects.core.imaging)
            implementation(projects.core.processing)
            implementation(libs.kotlinx.coroutines.core)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
        }
        androidMain.dependencies {
            implementation(libs.androidx.work.runtime)
            implementation(libs.koin.android)
            implementation(libs.kotlinx.coroutines.play.services)
            implementation(libs.mlkit.text.recognition.devanagari)
        }
        val desktopMain by getting {
            dependencies {
                val tesseract = libs.versions.tesseract.get()
                val leptonica = libs.versions.leptonica.get()
                val javacpp = libs.versions.javacpp.get()
                implementation("org.bytedeco:tesseract:$tesseract")
                listOf("linux-x86_64", "windows-x86_64").forEach { system ->
                    runtimeOnly("org.bytedeco:tesseract:$tesseract:$system")
                    runtimeOnly("org.bytedeco:leptonica:$leptonica:$system")
                    runtimeOnly("org.bytedeco:javacpp:$javacpp:$system")
                }
            }
        }
    }
}
