package com.codershubinc.aaxion_desk.core.file

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrivePathHelperTest {

    @Test
    fun testNormalizeAndParent() {
        assertEquals("/", DrivePathHelper.normalizePath("/"))
        assertEquals("/Movies", DrivePathHelper.normalizePath("/Movies/"))
        assertEquals("/Movies", DrivePathHelper.getParentPath("/Movies/SciFi"))
        assertFalse(DrivePathHelper.canNavigateUp("/"))
        assertTrue(DrivePathHelper.isAncestor("/Movies", "/Movies/SciFi"))
    }

    @Test
    fun testExternalMountBreadcrumbsCollapsed() {
        val segments = DrivePathHelper.buildBreadcrumbSegments("/run/media/swap/HDD/Movies/Action")
        assertEquals(3, segments.size)
        assertEquals("HDD", segments[0].name)
        assertEquals("/run/media/swap/HDD", segments[0].fullPath)
        assertTrue(segments[0].isRoot)
        assertTrue(segments[0].isExternal)
        assertEquals("Movies", segments[1].name)
        assertEquals("/run/media/swap/HDD/Movies", segments[1].fullPath)
        assertEquals("Action", segments[2].name)
        assertEquals("/run/media/swap/HDD/Movies/Action", segments[2].fullPath)
    }

    @Test
    fun testResolveInputPathAbsoluteRelativeAndDotSegments() {
        assertEquals("/Movies/SciFi", DrivePathHelper.resolveInputPath("/Home", "/Movies/SciFi/"))
        assertEquals("/Home/Music", DrivePathHelper.resolveInputPath("/Home", "Music"))
        assertEquals("/Movies", DrivePathHelper.resolveInputPath("/Home/User", "../../Movies/./"))
        assertEquals("/", DrivePathHelper.resolveInputPath("/Home", "/"))
        assertEquals("/Home", DrivePathHelper.resolveInputPath("/Home/", "   "))
    }
}
