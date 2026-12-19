package com.codershubinc.aaxion_desk.core.data

import com.codershubinc.aaxion_desk.core.AppConstants
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Locale

/**
 * Resolves OS-appropriate config, cache, and data directories for AaxionDesk
 * (XDG Base Directory specification on Linux, Application Support on macOS, AppData on Windows).
 */
object DesktopAppPaths {

    private val osName = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
    private val userHome: Path = Paths.get(System.getProperty("user.home", "."))

    val configDir: Path by lazy {
        val base = when {
            osName.contains("win") -> envPath("APPDATA") ?: userHome.resolve("AppData").resolve("Roaming")
            osName.contains("mac") -> userHome.resolve("Library").resolve("Application Support")
            else -> envPath("XDG_CONFIG_HOME") ?: userHome.resolve(".config")
        }
        base.resolve(AppConstants.APP_ID).also { Files.createDirectories(it) }
    }

    val cacheDir: Path by lazy {
        val base = when {
            osName.contains("win") -> envPath("LOCALAPPDATA") ?: userHome.resolve("AppData").resolve("Local")
            osName.contains("mac") -> userHome.resolve("Library").resolve("Caches")
            else -> envPath("XDG_CACHE_HOME") ?: userHome.resolve(".cache")
        }
        base.resolve(AppConstants.APP_ID).also { Files.createDirectories(it) }
    }

    val dataDir: Path by lazy {
        val base = when {
            osName.contains("win") -> envPath("LOCALAPPDATA") ?: userHome.resolve("AppData").resolve("Local")
            osName.contains("mac") -> userHome.resolve("Library").resolve("Application Support")
            else -> envPath("XDG_DATA_HOME") ?: userHome.resolve(".local").resolve("share")
        }
        base.resolve(AppConstants.APP_ID).also { Files.createDirectories(it) }
    }

    val stateDir: Path by lazy {
        val base = when {
            osName.contains("win") -> envPath("LOCALAPPDATA") ?: userHome.resolve("AppData").resolve("Local")
            osName.contains("mac") -> userHome.resolve("Library").resolve("Application Support")
            else -> envPath("XDG_STATE_HOME") ?: userHome.resolve(".local").resolve("state")
        }
        base.resolve(AppConstants.APP_ID).also { Files.createDirectories(it) }
    }

    private fun envPath(name: String): Path? =
        System.getenv(name)?.trim()?.takeIf { it.isNotEmpty() }?.let { Paths.get(it) }
}
