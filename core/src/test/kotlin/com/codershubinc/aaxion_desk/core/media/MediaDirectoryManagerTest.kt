package com.codershubinc.aaxion_desk.core.media

import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaDirectoryManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun resolvesInheritedDirectoryTypesAndPersistsAcrossInstances() {
        val dir = tempFolder.newFolder("prefs").toPath()
        val store1 = PreferencesStore(dir)
        val manager1 = MediaDirectoryManager(store1)

        manager1.setDirectoryType("/mnt/media/Series/", DirectoryMediaType.SERIES)
        manager1.setDirectoryType("/mnt/media/Movies", DirectoryMediaType.MOVIES)

        assertEquals(DirectoryMediaType.SERIES, manager1.getExplicitType("/mnt/media/Series"))
        assertEquals(DirectoryMediaType.SERIES, manager1.resolveDirectoryType("/mnt/media/Series/Severance/Season 01"))
        assertEquals(DirectoryMediaType.MOVIES, manager1.resolveDirectoryType("/mnt/media/Movies/Action"))
        assertEquals(DirectoryMediaType.NONE, manager1.resolveDirectoryType("/mnt/media/Documents"))

        // Reload in a second instance backed by the same config directory
        val manager2 = MediaDirectoryManager(PreferencesStore(dir))
        assertEquals(DirectoryMediaType.SERIES, manager2.resolveDirectoryType("/mnt/media/Series/Breaking Bad"))
        assertEquals(DirectoryMediaType.MOVIES, manager2.getExplicitType("/mnt/media/Movies"))

        // Resetting back to NONE clears designation
        manager2.setDirectoryType("/mnt/media/Movies", DirectoryMediaType.NONE)
        assertEquals(DirectoryMediaType.NONE, manager2.resolveDirectoryType("/mnt/media/Movies/Action"))
    }
}
