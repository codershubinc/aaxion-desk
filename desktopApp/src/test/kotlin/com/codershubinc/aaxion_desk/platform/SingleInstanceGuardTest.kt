package com.codershubinc.aaxion_desk.platform

import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SingleInstanceGuardTest {

    @Test
    fun primaryAcquiresLockAndSecondAttemptSignalsFocusWithoutDeletingSocket() {
        val tempStateDir = Files.createTempDirectory("aaxion-si-1-")
        try {
            val focusLatch = CountDownLatch(1)
            val primaryResult = SingleInstanceGuard.acquireOrFocusExisting(
                stateDir = tempStateDir,
                onFocusRequested = { focusLatch.countDown() }
            )
            assertTrue(primaryResult is SingleInstanceGuard.AcquisitionResult.Primary)
            val guard = (primaryResult as SingleInstanceGuard.AcquisitionResult.Primary).guard

            assertTrue(Files.exists(guard.lockPath))
            assertTrue(Files.exists(guard.socketPath))

            guard.use {
                val secondaryResult = SingleInstanceGuard.acquireOrFocusExisting(stateDir = tempStateDir)
                assertEquals(SingleInstanceGuard.AcquisitionResult.Secondary(focusSignaled = true), secondaryResult)
                assertTrue("Expected FOCUS command on primary socket", focusLatch.await(3, TimeUnit.SECONDS))
                assertTrue("Secondary must not delete active primary socket", Files.exists(guard.socketPath))
            }

            assertFalse("Socket should be deleted cleanly on primary close()", Files.exists(guard.socketPath))

            val nextPrimary = SingleInstanceGuard.acquireOrFocusExisting(stateDir = tempStateDir)
            assertTrue(nextPrimary is SingleInstanceGuard.AcquisitionResult.Primary)
            (nextPrimary as SingleInstanceGuard.AcquisitionResult.Primary).guard.close()
            assertFalse(Files.exists(nextPrimary.guard.socketPath))
        } finally {
            tempStateDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun removesStaleSocketAfterAcquiringLockAndReplaysEarlyFocusOnRegistration() {
        val tempStateDir = Files.createTempDirectory("aaxion-si-2-")
        try {
            val staleSock = tempStateDir.resolve(SingleInstanceGuard.SOCKET_FILE_NAME)
            Files.writeString(staleSock, "stale")
            assertTrue(Files.exists(staleSock))

            val primaryResult = SingleInstanceGuard.acquireOrFocusExisting(stateDir = tempStateDir)
            assertTrue(primaryResult is SingleInstanceGuard.AcquisitionResult.Primary)
            val guard = (primaryResult as SingleInstanceGuard.AcquisitionResult.Primary).guard

            guard.use {
                val secondaryResult = SingleInstanceGuard.acquireOrFocusExisting(stateDir = tempStateDir)
                assertEquals(SingleInstanceGuard.AcquisitionResult.Secondary(focusSignaled = true), secondaryResult)

                // Wait briefly for listener thread to record pendingFocus before handler attaches
                val lateFocusLatch = CountDownLatch(1)
                Thread.sleep(50L)
                guard.registerFocusHandler { lateFocusLatch.countDown() }
                assertTrue("Expected early FOCUS to replay on registerFocusHandler", lateFocusLatch.await(2, TimeUnit.SECONDS))
            }
        } finally {
            tempStateDir.toFile().deleteRecursively()
        }
    }

    @Test
    fun stateDirResolvesUnderAaxionDeskAndExists() {
        val stateDir = DesktopAppPaths.stateDir
        assertTrue(Files.isDirectory(stateDir))
        assertEquals("aaxion-desk", stateDir.fileName.toString())
    }
}
