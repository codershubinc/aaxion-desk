plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.retrofit)
    api(libs.retrofit.gson)
    api(libs.okhttp)
    api(libs.okhttp.logging)
    api(libs.gson)
    implementation(libs.jmdns)
    implementation(libs.sqlite.jdbc)
    implementation(libs.dbus.java.core)
    implementation(libs.dbus.java.transport.unix)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
}
