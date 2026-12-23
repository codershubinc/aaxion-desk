package com.codershubinc.aaxion_desk.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import com.codershubinc.aaxion_desk.core.media.mediasession.SquareArtworkEncoder
import com.codershubinc.aaxion_desk.core.network.ApiEndpoints
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class DesktopImageDecoderTest {

    @After
    fun tearDown() {
        ImageBitmapMemoryCache.clear()
    }

    @Test
    fun decodesSvgContentPreservingViewBoxAspectRatioEvenWithoutSvgUrlSuffix() {
        val svg = """
            <?xml version="1.0" encoding="UTF-8"?>
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 100">
                <rect width="200" height="100" fill="#3B82F6"/>
            </svg>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val svgUrl = "${ApiEndpoints.url("http://127.0.0.1:8080", ApiEndpoints.IMAGES.VIEW)}?path=/logo.svg"
        assertTrue(DesktopImageDecoder.looksLikeSvg(svg, url = svgUrl))
        val bitmap = DesktopImageDecoder.decodeBitmap(
            bytes = svg,
            url = svgUrl,
            contentType = "application/octet-stream",
            maxSvgSizePx = 512
        )

        assertNotNull(bitmap)
        assertEquals(512, bitmap!!.width)
        assertEquals(256, bitmap.height)
    }

    @Test
    fun downscalesOversizedRasterImagesToRequestedBoundsPreservingAspectRatio() {
        val img = BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.color = Color(0x10, 0xB9, 0x81)
        g.fillRect(0, 0, 800, 400)
        g.dispose()
        val pngBytes = ByteArrayOutputStream().apply { ImageIO.write(img, "png", this) }.toByteArray()

        val downscaled = DesktopImageDecoder.decodeBitmap(
            bytes = pngBytes,
            url = "http://127.0.0.1:8080/api/v1/music/artwork?id=1",
            contentType = "image/png",
            maxSvgSizePx = 160
        )

        assertNotNull(downscaled)
        assertEquals(160, downscaled!!.width)
        assertEquals(80, downscaled.height)
    }

    @Test
    fun imageBitmapMemoryCacheEnforcesByteBudgetAndReusesLargerBuckets() {
        val heroBitmap = ImageBitmap(512, 512)
        ImageBitmapMemoryCache.put("http://localhost/cover.jpg", 512, heroBitmap)

        // Smaller slot requests reuse the already-cached larger bucket instead of decoding a second copy.
        assertEquals(heroBitmap, ImageBitmapMemoryCache.getBestAvailable("http://localhost/cover.jpg", 160))
        assertTrue(ImageBitmapMemoryCache.currentBytes() <= 40L * 1024L * 1024L)

        // Adding many 1024x1024 bitmaps (4 MiB each) stays strictly under the 40 MiB cache ceiling.
        repeat(18) { idx ->
            ImageBitmapMemoryCache.put("http://localhost/poster_$idx.jpg", 1024, ImageBitmap(1024, 1024))
        }
        assertTrue("Cache exceeded 40 MiB cap: ${ImageBitmapMemoryCache.currentBytes()}", ImageBitmapMemoryCache.currentBytes() <= 40L * 1024L * 1024L)
        assertTrue("Expected eviction below 18 large entries, got ${ImageBitmapMemoryCache.currentSize()}", ImageBitmapMemoryCache.currentSize() <= 10)
    }

    @Test
    fun skiaArtworkFallbackCenterCropsWideSvgToFull512Square() {
        val wideSvg = """
            <?xml version="1.0" encoding="UTF-8"?>
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1280 720">
                <rect width="1280" height="720" fill="#DC2626"/>
                <rect x="280" y="0" width="720" height="720" fill="#10B981"/>
            </svg>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val jpegBytes = SquareArtworkEncoder.encodeSquareJpegFromBytes(
            bytes = wideSvg,
            contentType = "image/svg+xml",
            url = "http://127.0.0.1:8080/art.svg",
            maxSidePx = 512,
            fallbackDecoder = { bytes, ct, url, maxSide ->
                decodeSquareArtworkFallbackWithSkia(bytes, ct, url, maxSide)
            }
        )

        assertNotNull(jpegBytes)
        val decoded = ImageIO.read(jpegBytes!!.inputStream())
        assertEquals(512, decoded.width)
        assertEquals(512, decoded.height)
    }
}
