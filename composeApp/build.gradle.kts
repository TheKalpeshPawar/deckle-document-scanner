import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.convention.cmp.application)
    alias(libs.plugins.convention.licences)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.data)
            implementation(projects.core.designsystem)
            implementation(projects.core.drive)
            implementation(projects.core.export)
            implementation(projects.core.imaging)
            implementation(projects.core.ocr)
            implementation(projects.core.processing)
            implementation(projects.core.sync)
            implementation(projects.core.model)
            implementation(projects.feature.conflict)
            implementation(projects.feature.crop)
            implementation(projects.feature.editor)
            implementation(projects.feature.exportShare)
            implementation(projects.feature.library)
            implementation(projects.feature.scan)
            implementation(projects.feature.search)
            implementation(projects.feature.settings)
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.sentry)
            }
        }
    }
}

/** Home folder of the Java version that is packaged with the app. */
val packagedJava: Provider<String> = javaToolchains
    .launcherFor { languageVersion = JavaLanguageVersion.of(21) }
    .map { it.metadata.installationPath.asFile.path }

compose.desktop {
    application {
        mainClass = "com.thekalpeshpawar.documentscanner.MainKt"
        javaHome = packagedJava.get()
        jvmArgs += "-Dapp.version=${libs.versions.projectVersionName.get()} (${libs.versions.projectVersionCode.get()})"
        jvmArgs += "-Dsentry.dsn=${providers.gradleProperty("SENTRY_DSN").orElse(providers.environmentVariable("SENTRY_DSN")).getOrElse("")}"

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.Msi)
            packageName = "Deckle"
            packageVersion = libs.versions.projectVersionName.get()
            description = "Scan documents to PDF"
            licenseFile = rootProject.layout.projectDirectory.file("LICENSE")
            includeAllModules = true
            linux {
                iconFile = layout.projectDirectory.file("packaging/deckle.png")
                menuGroup = "Office"
                appCategory = "graphics"
                shortcut = true
                rpmLicenseType = "GPL-3.0-only"
            }
            windows {
                iconFile = layout.projectDirectory.file("packaging/deckle.ico")
                menu = true
                shortcut = true
                perUserInstall = true
                upgradeUuid = "bad8f7bf-e137-4dd5-aac9-9a01a8a7b1d1"
            }
        }
    }
}

tasks.exportLicences {
    configuration = "desktopRuntimeClasspath"
    additional = mapOf("Leptonica" to "BSD-2-Clause", "Tesseract" to "Apache-2.0")
    output = rootProject.layout.projectDirectory.file("feature/settings/src/desktopMain/composeResources/files/licences.json")
}

/** Builds a package for Arch Linux and related systems from the app folder. */
tasks.register<Exec>("packageArch") {
    dependsOn("createDistributable")
    val target = layout.buildDirectory.dir("compose/binaries/main/arch").get().asFile
    workingDir = layout.projectDirectory.dir("packaging/linux").asFile
    environment("DECKLE_VERSION", libs.versions.projectVersionName.get())
    environment("DECKLE_APP", layout.buildDirectory.dir("compose/binaries/main/app/Deckle").get().asFile.path)
    environment("PKGDEST", target.path)
    environment("BUILDDIR", layout.buildDirectory.dir("compose/arch").get().asFile.path)
    commandLine("makepkg", "--force", "--clean", "--nodeps")
    doFirst { target.mkdirs() }
}

/** Builds one file that runs on most Linux systems without installation. Needs `appimagetool` on the path. */
tasks.register<Exec>("packageLinuxAppImage") {
    dependsOn("createDistributable")
    val target = layout.buildDirectory.dir("compose/binaries/main/appimage").get().asFile
    workingDir = layout.projectDirectory.dir("packaging/linux").asFile
    environment("DECKLE_VERSION", libs.versions.projectVersionName.get())
    environment("DECKLE_APP", layout.buildDirectory.dir("compose/binaries/main/app/Deckle").get().asFile.path)
    environment("DECKLE_WORK", layout.buildDirectory.dir("compose/appimage").get().asFile.path)
    environment("DECKLE_TARGET", target.path)
    commandLine("bash", "appimage.sh")
}
