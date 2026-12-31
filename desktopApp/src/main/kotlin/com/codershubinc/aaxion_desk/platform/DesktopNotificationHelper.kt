package com.codershubinc.aaxion_desk.platform

import java.awt.SystemTray
import java.awt.TrayIcon
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Fires native OS desktop notifications (notify-send on Linux, osascript on macOS, SystemTray fallback).
 */
object DesktopNotificationHelper {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "aaxion-desktop-notify").apply { isDaemon = true }
    }

    @Volatile
    private var trayIcon: TrayIcon? = null

    fun show(title: String, message: String) {
        val cleanTitle = title.trim().ifBlank { "Aaxion Desk" }
        val cleanMsg = message.trim()
        if (cleanMsg.isBlank() && title.isBlank()) return
        executor.execute {
            val os = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
            val sent = when {
                "linux" in os -> runCatching {
                    ProcessBuilder("notify-send", "-a", "Aaxion Desk", cleanTitle, cleanMsg)
                        .start()
                        .waitFor() == 0
                }.getOrDefault(false)
                "mac" in os -> runCatching {
                    val escapedTitle = cleanTitle.replace("\"", "\\\"")
                    val escapedMsg = cleanMsg.replace("\"", "\\\"")
                    ProcessBuilder(
                        "osascript",
                        "-e",
                        "display notification \"$escapedMsg\" with title \"$escapedTitle\""
                    ).start().waitFor() == 0
                }.getOrDefault(false)
                else -> false
            }
            if (!sent) {
                runCatching {
                    if (SystemTray.isSupported()) {
                        val icon = trayIcon ?: run {
                            val img = java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                            TrayIcon(img, "Aaxion Desk").also {
                                it.isImageAutoSize = true
                                SystemTray.getSystemTray().add(it)
                                trayIcon = it
                            }
                        }
                        icon.displayMessage(cleanTitle, cleanMsg, TrayIcon.MessageType.INFO)
                    }
                }
            }
        }
    }
}
