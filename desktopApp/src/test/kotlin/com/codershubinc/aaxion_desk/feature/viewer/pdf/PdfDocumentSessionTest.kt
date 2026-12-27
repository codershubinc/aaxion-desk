package com.codershubinc.aaxion_desk.feature.viewer.pdf

import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PdfDocumentSessionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createSamplePdf(name: String, pages: List<String>, password: String? = null): File {
        val outFile = tempFolder.newFile(name)
        PDDocument().use { doc ->
            val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
            pages.forEach { text ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { stream ->
                    stream.beginText()
                    stream.setFont(font, 12f)
                    stream.newLineAtOffset(50f, 750f)
                    stream.showText(text)
                    stream.endText()
                }
            }
            if (password != null) {
                val ap = AccessPermission()
                val policy = StandardProtectionPolicy(password, password, ap)
                policy.encryptionKeyLength = 128
                doc.protect(policy)
            }
            doc.save(outFile)
        }
        return outFile
    }

    @Test
    fun opensRendersExtractsAndSearchesMultiPagePdf() {
        val pdf = createSamplePdf(
            "sample.pdf",
            listOf(
                "Introduction to Aaxion Desktop Streaming",
                "Architecture guide with PDFBox rendering",
                "Appendix with Aaxion release checklist"
            )
        )

        val outcome = PdfDocumentSession.open(pdf, maxCachedPages = 2)
        assertTrue(outcome is PdfDocumentSession.OpenOutcome.Success)
        val session = (outcome as PdfDocumentSession.OpenOutcome.Success).session
        session.use {
            assertEquals(3, it.pageCount)
            assertTrue(it.getPageAspectRatio(0) in 0.6f..0.8f)

            val p0 = it.renderPage(0, targetDpi = 96)
            val p1 = it.renderPage(1, targetDpi = 96)
            val p2 = it.renderPage(2, targetDpi = 96)
            assertNotNull(p0)
            assertNotNull(p1)
            assertNotNull(p2)
            assertNotNull(it.renderThumbnail(0))

            assertTrue(it.extractPageText(1).contains("PDFBox"))
            val matches = it.search("Aaxion")
            assertEquals(listOf(0, 2), matches.map { m -> m.pageIndex })
        }
    }

    @Test
    fun detectsAndUnlocksPasswordProtectedPdf() {
        val pdf = createSamplePdf("locked.pdf", listOf("Secret Document Content"), password = "secret123")

        val locked = PdfDocumentSession.open(pdf)
        assertTrue(locked is PdfDocumentSession.OpenOutcome.PasswordRequired)

        val wrong = PdfDocumentSession.open(pdf, "wrong")
        assertTrue(wrong is PdfDocumentSession.OpenOutcome.PasswordRequired)

        val unlocked = PdfDocumentSession.open(pdf, "secret123")
        assertTrue(unlocked is PdfDocumentSession.OpenOutcome.Success)
        (unlocked as PdfDocumentSession.OpenOutcome.Success).session.use {
            assertEquals(1, it.pageCount)
            assertTrue(it.extractPageText(0).contains("Secret Document"))
        }
    }
}
