package com.codershubinc.aaxion_desk.core.media.mediasession

import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageOutputStream
import kotlin.math.min

/**
 * Center-crops artwork to a 1:1 square and encodes it as a bounded JPEG for both
 * stats artwork uploads and OS MediaSession / MPRIS2 notification artwork.
 */
object SquareArtworkEncoder {
    const val MAX_SIZE_PX: Int = 512
    const val JPEG_QUALITY: Float = 0.80f

    fun looksLikeSvg(bytes: ByteArray, contentType: String = "", url: String = ""): Boolean {
        if (contentType.contains("svg", ignoreCase = true)) return true
        if (url.substringBefore('?').endsWith(".svg", ignoreCase = true)) return true
        val sampleLen = min(bytes.size, 512)
        if (sampleLen == 0) return false
        val header = String(bytes, 0, sampleLen, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return header.contains("<svg", ignoreCase = true)
    }

    /**
     * Center-crops [source] to `min(width, height)` first and scales down to at most
     * [maxSidePx] x [maxSidePx], composite over opaque black RGB.
     */
    fun cropToSquareBufferedImage(
        source: BufferedImage,
        maxSidePx: Int = MAX_SIZE_PX
    ): BufferedImage {
        val boundedMax = maxSidePx.coerceIn(32, 2048)
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)
        val cropSide = min(srcW, srcH)
        val cropX = (srcW - cropSide) / 2
        val cropY = (srcH - cropSide) / 2
        val targetSide = min(cropSide, boundedMax)

        val out = BufferedImage(targetSide, targetSide, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.color = Color.BLACK
            g.fillRect(0, 0, targetSide, targetSide)
            g.drawImage(
                source,
                0, 0, targetSide, targetSide,
                cropX, cropY, cropX + cropSide, cropY + cropSide,
                null
            )
        } finally {
            g.dispose()
        }
        return out
    }

    fun encodeSquareJpeg(
        source: BufferedImage,
        maxSidePx: Int = MAX_SIZE_PX,
        quality: Float = JPEG_QUALITY
    ): ByteArray? = runCatching {
        val square = cropToSquareBufferedImage(source, maxSidePx)
        val writer = ImageIO.getImageWritersByFormatName("jpg").asSequence().firstOrNull()
            ?: return@runCatching null
        try {
            val param = writer.defaultWriteParam.apply {
                if (canWriteCompressed()) {
                    compressionMode = ImageWriteParam.MODE_EXPLICIT
                    compressionQuality = quality.coerceIn(0.1f, 1.0f)
                }
            }
            ByteArrayOutputStream().use { baos ->
                MemoryCacheImageOutputStream(baos).use { mcios ->
                    writer.output = mcios
                    writer.write(null, IIOImage(square, null, null), param)
                    mcios.flush()
                }
                baos.toByteArray()
            }
        } finally {
            writer.dispose()
            square.flush()
        }
    }.getOrNull()

    /**
     * Decodes raw image bytes at full source resolution before center-cropping so wide/tall
     * images (e.g. 1280x720) crop to a full [maxSidePx] x [maxSidePx] square instead of
     * losing resolution from a long-edge pre-downscale. Uses [fallbackDecoder] when standard
     * ImageIO cannot decode (e.g. WebP or SVG).
     */
    fun encodeSquareJpegFromBytes(
        bytes: ByteArray,
        contentType: String = "",
        url: String = "",
        maxSidePx: Int = MAX_SIZE_PX,
        quality: Float = JPEG_QUALITY,
        fallbackDecoder: ((bytes: ByteArray, contentType: String, url: String, maxSidePx: Int) -> BufferedImage?)? = null
    ): ByteArray? {
        if (bytes.isEmpty()) return null
        val isSvg = looksLikeSvg(bytes, contentType, url)
        var decoded: BufferedImage? = null
        try {
            decoded = if (!isSvg) {
                runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull()
            } else {
                null
            }
            if (decoded == null && fallbackDecoder != null) {
                decoded = runCatching {
                    fallbackDecoder.invoke(bytes, contentType, url, maxSidePx)
                }.getOrNull()
            }
            val img = decoded ?: return null
            if (img.width <= 0 || img.height <= 0) return null
            return encodeSquareJpeg(img, maxSidePx = maxSidePx, quality = quality)
        } finally {
            decoded?.flush()
        }
    }
}
