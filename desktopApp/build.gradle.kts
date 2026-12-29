import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.io.File

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.compose.hot.reload)
}

kotlin {
    jvmToolchain(21)
}

val targetOs = providers.gradleProperty("targetOs").orNull?.lowercase()

dependencies {
    val composeDesktopDep = when (targetOs) {
        "windows", "win", "windows-x64" -> compose.desktop.windows_x64
        "linux", "linux-x64" -> compose.desktop.linux_x64
        "macos", "macos-arm64" -> compose.desktop.macos_arm64
        "macos-x64" -> compose.desktop.macos_x64
        else -> compose.desktop.currentOs
    }
    implementation(project(":core"))
    implementation(composeDesktopDep)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.vlcj)
    implementation(libs.pdfbox)

    testImplementation(libs.junit)
    if (targetOs != null) {
        testRuntimeOnly(compose.desktop.currentOs)
    }
}

compose.desktop {
    application {
        mainClass = "com.codershubinc.aaxion_desk.MainKt"
        jvmArgs(
            "-Xms64m",
            "-Xmx384m",
            "-XX:+UseG1GC",
            "-XX:G1PeriodicGCInterval=30000",
            "-XX:+UseStringDeduplication"
        )

        nativeDistributions {
            val hasDpkgDeb = System.getenv("PATH")
                ?.split(File.pathSeparator)
                ?.any { dir -> File(dir, "dpkg-deb").canExecute() }
                ?: false
            val formats = buildList {
                add(TargetFormat.AppImage)
                if (hasDpkgDeb) add(TargetFormat.Deb)
                add(TargetFormat.Exe)
                add(TargetFormat.Msi)
                add(TargetFormat.Dmg)
            }
            targetFormats(*formats.toTypedArray())
            modules("java.instrument", "java.sql", "jdk.security.auth", "jdk.unsupported")
            packageName = "AaxionDesk"
            packageVersion = "1.0.0"
            description = "Personal Cloud Drive & Media Streaming Desktop Client"
            vendor = "CodersHub Inc."

            linux {
                iconFile.set(project.file("src/main/resources/icons/aaxion_logo.png"))
            }
            windows {
                iconFile.set(project.file("src/main/resources/icons/aaxion_logo.ico"))
                menuGroup = "AaxionDesk"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "a6c5e7d2-3b41-4f8a-9c2d-8e1f0b5a4d7c"
            }
        }
    }
}
