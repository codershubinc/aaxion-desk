package com.codershubinc.aaxion_desk.platform

import com.codershubinc.aaxion_desk.core.data.DesktopAppPaths
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.ClosedChannelException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * OS-level single-instance lock (`aaxion-desk.lock`) paired with a Unix domain control socket
 * (`aaxion-desk.sock`) under `$XDG_STATE_HOME/aaxion-desk/` (`~/.local/state/aaxion-desk/`).
 */
class SingleInstanceGuard private constructor(
    val lockPath: Path,
    val socketPath: Path,
    private val lockChannel: FileChannel,
    private val fileLock: FileLock,
    private val serverChannel: ServerSocketChannel?
) : AutoCloseable {

    private val closed = AtomicBoolean(false)
    private val focusHandler = AtomicReference<(() -> Unit)?>(null)
    private val pendingFocus = AtomicBoolean(false)
    private var listenerThread: Thread? = null

    sealed interface AcquisitionResult {
        data class Primary(val guard: SingleInstanceGuard) : AcquisitionResult
        data class Secondary(val focusSignaled: Boolean) : AcquisitionResult
    }

    /**
     * Registers (or replaces) the callback triggered whenever a second instance sends `FOCUS`.
     * If a `FOCUS` command arrived during early startup before the window attached, the handler
     * is invoked immediately upon registration.
     */
    fun registerFocusHandler(handler: () -> Unit) {
        focusHandler.set(handler)
        if (!closed.get() && pendingFocus.compareAndSet(true, false)) {
            runCatching { handler.invoke() }
        }
    }

    private fun startListener() {
        val server = serverChannel ?: return
        val thread = Thread({
            while (!closed.get()) {
                try {
                    val client = server.accept()
                    client.use { ch ->
                        handleClientConnection(ch)
                    }
                } catch (_: ClosedChannelException) {
                    break
                } catch (_: Throwable) {
                    if (closed.get()) break
                }
            }
        }, "aaxion-desk-single-instance").apply {
            isDaemon = true
            start()
        }
        listenerThread = thread
    }

    private fun handleClientConnection(client: SocketChannel) {
        val reader = BufferedReader(InputStreamReader(Channels.newInputStream(client), StandardCharsets.UTF_8))
        while (!closed.get()) {
            val line = reader.readLine() ?: break
            if (line.trim().equals(COMMAND_FOCUS, ignoreCase = true)) {
                dispatchFocusRequest()
                break
            }
        }
    }

    private fun dispatchFocusRequest() {
        val handler = focusHandler.get()
        if (handler != null) {
            runCatching { handler.invoke() }
        } else {
            pendingFocus.set(true)
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return

        runCatching { serverChannel?.close() }
        listenerThread?.let { thread ->
            thread.interrupt()
            runCatching { thread.join(300) }
        }
        listenerThread = null

        if (serverChannel != null) {
            runCatching { Files.deleteIfExists(socketPath) }
        }
        runCatching {
            if (fileLock.isValid) {
                fileLock.release()
            }
        }
        runCatching { lockChannel.close() }
    }

    companion object {
        const val LOCK_FILE_NAME = "aaxion-desk.lock"
        const val SOCKET_FILE_NAME = "aaxion-desk.sock"
        const val COMMAND_FOCUS = "FOCUS"

        fun acquireOrFocusExisting(
            stateDir: Path = DesktopAppPaths.stateDir,
            onFocusRequested: (() -> Unit)? = null
        ): AcquisitionResult {
            Files.createDirectories(stateDir)
            val lockPath = stateDir.resolve(LOCK_FILE_NAME)
            val socketPath = stateDir.resolve(SOCKET_FILE_NAME)

            val channel = FileChannel.open(
                lockPath,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE
            )

            val lock = try {
                channel.tryLock()
            } catch (_: OverlappingFileLockException) {
                null
            } catch (err: Throwable) {
                runCatching { channel.close() }
                throw err
            }

            if (lock == null) {
                runCatching { channel.close() }
                val signaled = sendFocusCommandWithRetry(socketPath)
                return AcquisitionResult.Secondary(focusSignaled = signaled)
            }

            // Only remove stale socket files AFTER holding the exclusive file lock so an active
            // primary instance's control socket is never clobbered.
            runCatching { Files.deleteIfExists(socketPath) }

            val serverChannel = try {
                ServerSocketChannel.open(StandardProtocolFamily.UNIX).apply {
                    bind(UnixDomainSocketAddress.of(socketPath))
                }
            } catch (_: Throwable) {
                null
            }

            val guard = SingleInstanceGuard(
                lockPath = lockPath,
                socketPath = socketPath,
                lockChannel = channel,
                fileLock = lock,
                serverChannel = serverChannel
            )
            if (onFocusRequested != null) {
                guard.registerFocusHandler(onFocusRequested)
            }
            guard.startListener()
            return AcquisitionResult.Primary(guard)
        }

        private fun sendFocusCommandWithRetry(
            socketPath: Path,
            attempts: Int = 5,
            retryDelayMs: Long = 35L
        ): Boolean {
            repeat(attempts) { attempt ->
                if (sendFocusCommand(socketPath)) return true
                if (attempt < attempts - 1) {
                    runCatching { Thread.sleep(retryDelayMs) }
                }
            }
            return false
        }

        private fun sendFocusCommand(socketPath: Path): Boolean {
            return try {
                SocketChannel.open(StandardProtocolFamily.UNIX).use { client ->
                    client.connect(UnixDomainSocketAddress.of(socketPath))
                    val payload = ByteBuffer.wrap("$COMMAND_FOCUS\n".toByteArray(StandardCharsets.UTF_8))
                    while (payload.hasRemaining()) {
                        client.write(payload)
                    }
                    true
                }
            } catch (_: Throwable) {
                false
            }
        }
    }
}
