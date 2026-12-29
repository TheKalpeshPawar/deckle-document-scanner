plugins {
    alias(libs.plugins.convention.jvm.library)
}

dependencies {
    implementation(projects.core.model)
    compileOnly(libs.opencv.desktop)
}
