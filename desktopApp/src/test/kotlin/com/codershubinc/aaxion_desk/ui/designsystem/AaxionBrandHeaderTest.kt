package com.codershubinc.aaxion_desk.ui.designsystem

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.codershubinc.aaxion_desk.ui.designsystem.components.AaxionBrandIcon
import com.codershubinc.aaxion_desk.ui.theme.AaxionDeskTheme
import com.codershubinc.aaxion_desk.ui.theme.AccentAmber
import com.codershubinc.aaxion_desk.ui.theme.AccentEmerald
import com.codershubinc.aaxion_desk.ui.theme.AccentPrimary
import com.codershubinc.aaxion_desk.ui.theme.AccentViolet
import com.codershubinc.aaxion_desk.ui.theme.TextSecondary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AaxionBrandHeaderTest {

    @Test
    fun resolveAaxionPageBrandingMapsAllTabsToExpectedSuffixColorAndAsset() {
        val accent = AccentPrimary

        val home = resolveAaxionPageBranding(0, accent)
        assertNull(home.suffix)
        assertEquals(AaxionBrandIconAsset.LOGO, home.iconAsset)

        val drive = resolveAaxionPageBranding(1, accent)
        assertEquals("drive", drive.suffix)
        assertEquals(accent, drive.suffixColor)
        assertEquals(AaxionBrandIconAsset.LOGO, drive.iconAsset)

        val music = resolveAaxionPageBranding(2, accent)
        assertEquals("music", music.suffix)
        assertEquals(AccentEmerald, music.suffixColor)
        assertEquals(AaxionBrandIconAsset.MUSIC_LOGO, music.iconAsset)

        val hub = resolveAaxionPageBranding(3, accent)
        assertEquals("hub", hub.suffix)
        assertEquals(AccentViolet, hub.suffixColor)
        assertEquals(AaxionBrandIconAsset.LOGO, hub.iconAsset)

        val prefs = resolveAaxionPageBranding(4, accent)
        assertEquals("prefs", prefs.suffix)
        assertEquals(accent, prefs.suffixColor)
        assertEquals(AaxionBrandIconAsset.LOGO, prefs.iconAsset)

        val watch = resolveAaxionPageBranding(5, accent)
        assertEquals("watch", watch.suffix)
        assertEquals(AccentAmber, watch.suffixColor)
        assertEquals(AaxionBrandIconAsset.LOGO, watch.iconAsset)

        val about = resolveAaxionPageBranding(6, accent)
        assertEquals("about", about.suffix)
        assertEquals(TextSecondary, about.suffixColor)
        assertEquals(AaxionBrandIconAsset.LOGO, about.iconAsset)

        val net = resolveAaxionPageBranding(7, accent)
        assertEquals("net", net.suffix)
        assertEquals(accent, net.suffixColor)
        assertEquals(AaxionBrandIconAsset.LOGO, net.iconAsset)
    }

    @Test
    fun loadsCustomLogoAndMusicLogoPngAssetsCleanlyFromClasspath() {
        val logo = AaxionBrandResourceCache.loadBitmap(AaxionBrandIconAsset.LOGO)
        val musicLogo = AaxionBrandResourceCache.loadBitmap(AaxionBrandIconAsset.MUSIC_LOGO)

        assertNotNull(logo)
        assertNotNull(musicLogo)
        assertEquals(512, logo?.width)
        assertEquals(512, logo?.height)
        assertEquals(512, musicLogo?.width)
        assertEquals(512, musicLogo?.height)
    }

    @Test
    fun rendersDynamicBrandWordmarkAndIconsInComposeScene() {
        val scene = ImageComposeScene(width = 360, height = 160, density = Density(1f)) {
            AaxionDeskTheme {
                AaxionBrandIcon()
                AaxionDynamicBrandWordmark(suffix = "music", suffixColor = AccentEmerald)
                AaxionBrandArtwork(asset = AaxionBrandIconAsset.MUSIC_LOGO)
            }
        }
        try {
            val frame = scene.render(1_000_000_000L)
            assertTrue(frame.width == 360)
        } finally {
            scene.close()
        }
    }
}
