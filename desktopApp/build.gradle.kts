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

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.vlcj)

    testImplementation(libs.junit)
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
            }
        }
    }
}
