package com.codershubinc.aaxion_desk.feature.viewer.pdf

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import java.io.Closeable
import java.io.File
import java.util.LinkedHashMap

/**
 * Result of searching PDF text across pages.
 */
data class PdfSearchMatch(
    val pageIndex: Int,
    val occurrences: Int,
    val snippet: String
)

/**
 * Thread-safe PDFBox document wrapper with bounded LRU bitmap caching for low-heap Desktop rendering.
 */
class PdfDocumentSession private constructor(
    private val document: PDDocument,
    private val maxCachedPages: Int = DEFAULT_MAX_CACHED_PAGES
) : Closeable {

    private val lock = Any()
    private val renderer = PDFRenderer(document)

    val pageCount: Int = document.numberOfPages

    private val pageCache = object : LinkedHashMap<Pair<Int, Int>, ImageBitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Int, Int>, ImageBitmap>?): Boolean {
            return size > maxCachedPages
        }
    }

    private val thumbCache = object : LinkedHashMap<Int, ImageBitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ImageBitmap>?): Boolean {
            return size > DEFAULT_MAX_CACHED_THUMBS
        }
    }

    private val pageTextCache = HashMap<Int, String>()

    fun getPageAspectRatio(pageIndex: Int): Float {
        synchronized(lock) {
            if (pageIndex !in 0 until pageCount) return DEFAULT_A4_ASPECT
            val box = document.getPage(pageIndex).cropBox ?: document.getPage(pageIndex).mediaBox
            val w = box?.width ?: 0f
            val h = box?.height ?: 0f
            return if (w > 1f && h > 1f) (w / h).coerceIn(0.35f, 3.0f) else DEFAULT_A4_ASPECT
        }
    }

    fun renderPage(pageIndex: Int, targetDpi: Int = 144): ImageBitmap? {
        if (pageIndex !in 0 until pageCount) return null
        val clampedDpi = targetDpi.coerceIn(72, 216)
        val key = pageIndex to clampedDpi
        synchronized(lock) {
            pageCache[key]?.let { return it }
            val page = document.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val widthPt = (box?.width ?: 595f).coerceAtLeast(100f)
            val heightPt = (box?.height ?: 842f).coerceAtLeast(100f)
            val maxDimPt = maxOf(widthPt, heightPt)
            val maxAllowedDpi = (MAX_RENDER_DIM_PX / maxDimPt) * 72f
            val effectiveDpi = clampedDpi.toFloat().coerceAtMost(maxAllowedDpi).coerceAtLeast(56f)

            val bitmap = renderer.renderImageWithDPI(pageIndex, effectiveDpi, ImageType.RGB)
                .toComposeImageBitmap()
            pageCache[key] = bitmap
            return bitmap
        }
    }

    fun renderThumbnail(pageIndex: Int): ImageBitmap? {
        if (pageIndex !in 0 until pageCount) return null
        synchronized(lock) {
            thumbCache[pageIndex]?.let { return it }
            val bitmap = renderer.renderImageWithDPI(pageIndex, 36f, ImageType.RGB)
                .toComposeImageBitmap()
            thumbCache[pageIndex] = bitmap
            return bitmap
        }
    }

    fun extractPageText(pageIndex: Int): String {
        if (pageIndex !in 0 until pageCount) return ""
        synchronized(lock) {
            pageTextCache[pageIndex]?.let { return it }
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
                startPage = pageIndex + 1
                endPage = pageIndex + 1
            }
            val text = stripper.getText(document).orEmpty().trim()
            pageTextCache[pageIndex] = text
            return text
        }
    }

    fun search(query: String): List<PdfSearchMatch> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val lowerNeedle = needle.lowercase()
        val matches = mutableListOf<PdfSearchMatch>()
        for (idx in 0 until pageCount) {
            val text = extractPageText(idx)
            if (text.isEmpty()) continue
            val lowerText = text.lowercase()
            var count = 0
            var firstHit = -1
            var cursor = 0
            while (true) {
                val found = lowerText.indexOf(lowerNeedle, cursor)
                if (found < 0) break
                if (firstHit < 0) firstHit = found
                count++
                cursor = found + lowerNeedle.length
            }
            if (count > 0 && firstHit >= 0) {
                val start = (firstHit - 28).coerceAtLeast(0)
                val end = (firstHit + needle.length + 42).coerceAtMost(text.length)
                val snippet = text.substring(start, end).replace(Regex("\\s+"), " ").trim()
                matches.add(PdfSearchMatch(pageIndex = idx, occurrences = count, snippet = snippet))
            }
        }
        return matches
    }

    override fun close() {
        synchronized(lock) {
            pageCache.clear()
            thumbCache.clear()
            pageTextCache.clear()
            runCatching { document.close() }
        }
    }

    companion object {
        private const val DEFAULT_MAX_CACHED_PAGES = 8
        private const val DEFAULT_MAX_CACHED_THUMBS = 28
        private const val MAX_RENDER_DIM_PX = 2000f
        private const val DEFAULT_A4_ASPECT = 0.707f

        fun open(file: File, password: String? = null, maxCachedPages: Int = DEFAULT_MAX_CACHED_PAGES): OpenOutcome {
            return try {
                val doc = if (password.isNullOrEmpty()) {
                    Loader.loadPDF(file)
                } else {
                    Loader.loadPDF(file, password)
                }
                OpenOutcome.Success(PdfDocumentSession(doc, maxCachedPages = maxCachedPages))
            } catch (_: InvalidPasswordException) {
                OpenOutcome.PasswordRequired
            } catch (t: Throwable) {
                OpenOutcome.Error(t.localizedMessage ?: "Failed to open PDF document")
            }
        }
    }

    sealed interface OpenOutcome {
        data class Success(val session: PdfDocumentSession) : OpenOutcome
        data object PasswordRequired : OpenOutcome
        data class Error(val message: String) : OpenOutcome
    }
}
