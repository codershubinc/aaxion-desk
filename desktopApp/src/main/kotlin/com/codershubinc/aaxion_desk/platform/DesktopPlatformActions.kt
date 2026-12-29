package com.codershubinc.aaxion_desk.platform

import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

object DesktopPlatformActions {

    fun copyToClipboard(text: String) {
        runCatching {
            val clipboard = Toolkit.getDefaultToolkit().systemClipboard
            clipboard.setContents(StringSelection(text), null)
        }
    }

    fun readClipboardText(): String? {
        return runCatching {
            val clipboard = Toolkit.getDefaultToolkit().systemClipboard
            if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
                clipboard.getData(DataFlavor.stringFlavor) as? String
            } else {
                null
            }
        }.getOrNull()
    }

    fun openUrl(url: String): Boolean {
        return runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url))
                true
            } else {
                Runtime.getRuntime().exec(arrayOf("xdg-open", url))
                true
            }
        }.getOrDefault(false)
    }

    fun openLocalFile(path: Path): Boolean {
        return runCatching {
            val file = path.toFile()
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(file)
                true
            } else {
                Runtime.getRuntime().exec(arrayOf("xdg-open", file.absolutePath))
                true
            }
        }.getOrDefault(false)
    }

    fun pickImageFile(): File? {
        return runCatching {
            val chooser = JFileChooser().apply {
                dialogTitle = "Select Image"
                isMultiSelectionEnabled = false
                fileFilter = FileNameExtensionFilter("Images (JPG, PNG, WebP, GIF)", "jpg", "jpeg", "png", "webp", "gif")
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFile?.takeIf { it.isFile }
            } else {
                null
            }
        }.getOrNull()
    }

    fun pickFilesForUpload(): List<Path> {
        return runCatching {
            val chooser = JFileChooser().apply {
                isMultiSelectionEnabled = true
                dialogTitle = "Select Files to Upload"
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFiles.map { it.toPath() }
            } else {
                emptyList()
            }
        }.getOrElse {
            val dialog = FileDialog(null as Frame?, "Select Files to Upload", FileDialog.LOAD).apply {
                isMultipleMode = true
                isVisible = true
            }
            dialog.files?.map { it.toPath() }.orEmpty()
        }
    }

    fun pickDownloadDestination(suggestedFileName: String): Path? {
        return runCatching {
            val downloadsDir = Paths.get(System.getProperty("user.home", "."), "Downloads").toFile()
            val chooser = JFileChooser(downloadsDir).apply {
                selectedFile = File(downloadsDir, suggestedFileName)
                dialogTitle = "Save Downloaded File"
            }
            if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFile.toPath()
            } else {
                null
            }
        }.getOrDefault(null)
    }

    fun pickDownloadDirectory(): Path? {
        return runCatching {
            val downloadsDir = Paths.get(System.getProperty("user.home", "."), "Downloads").toFile()
            val chooser = JFileChooser(downloadsDir).apply {
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                isAcceptAllFileFilterUsed = false
                dialogTitle = "Select Folder for Batch Download"
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFile.toPath()
            } else {
                null
            }
        }.getOrDefault(null)
    }

    fun resolveUniqueDestination(directory: Path, fileName: String): Path {
        val candidate = directory.resolve(fileName)
        if (!Files.exists(candidate)) return candidate
        val dotIdx = fileName.lastIndexOf('.')
        val base = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
        val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
        var counter = 1
        while (true) {
            val next = directory.resolve("$base ($counter)$ext")
            if (!Files.exists(next)) return next
            counter++
        }
    }
}
