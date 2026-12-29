rootProject.name = "DocumentScanner"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

include(":androidApp")
include(":composeApp")
include(":core:common")
include(":core:model")
include(":core:data")
include(":core:database")
include(":core:datastore")
include(":core:image-storage")
include(":core:designsystem")
include(":core:ui")
include(":core:imaging")
include(":core:imaging-opencv")
include(":core:processing")
include(":core:drive")
include(":core:export")
include(":core:ocr")
include(":core:sync")
include(":feature:scan")
include(":feature:conflict")
include(":feature:crop")
include(":feature:editor")
include(":feature:export-share")
include(":feature:library")
include(":feature:search")
include(":feature:settings")
