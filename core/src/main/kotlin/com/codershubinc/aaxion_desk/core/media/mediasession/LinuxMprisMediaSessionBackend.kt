package com.codershubinc.aaxion_desk.core.media.mediasession

import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.exceptions.DBusException
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.Variant
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Root MPRIS2 D-Bus interface (`org.mpris.MediaPlayer2`).
 */
@DBusInterfaceName("org.mpris.MediaPlayer2")
interface MprisRootInterface : DBusInterface {
    fun Raise()
    fun Quit()
}

/**
 * Playback MPRIS2 D-Bus interface (`org.mpris.MediaPlayer2.Player`).
 */
@DBusInterfaceName("org.mpris.MediaPlayer2.Player")
interface MprisPlayerInterface : DBusInterface {
    fun Next()
    fun Previous()
    fun Pause()
    fun PlayPause()
    fun Stop()
    fun Play()
    fun Seek(Offset: Long)
    fun SetPosition(TrackId: DBusPath, Position: Long)
    fun OpenUri(Uri: String)

    class Seeked(path: String, val Position: Long) : DBusSignal(path, Position)
}

internal interface DesktopMediaSessionBackend {
    fun update(metadata: MediaSessionMetadata?, localArtworkUri: String?)
    fun notifySeeked(positionMs: Long)
    fun close()
}

/**
 * Publishes active audio & video playback onto the Linux D-Bus session bus using the
 * standard MPRIS2 protocol (`org.mpris.MediaPlayer2` & `org.mpris.MediaPlayer2.Player`),
 * enabling OS media notifications, panel widgets, lockscreen controls, and `playerctl`.
 */
internal class LinuxMprisMediaSessionBackend(
    private val callbacksProvider: () -> MediaSessionCallbacks?,
    private val preferredBusName: String = BUS_NAME_BASE
) : DesktopMediaSessionBackend {

    companion object {
        const val OBJECT_PATH = "/org/mpris/MediaPlayer2"
        const val BUS_NAME_BASE = "org.mpris.MediaPlayer2.AaxionDesk"
        const val ROOT_IFACE = "org.mpris.MediaPlayer2"
        const val PLAYER_IFACE = "org.mpris.MediaPlayer2.Player"

        fun toSafeTrackObjectPath(trackId: String): DBusPath {
            val source = trackId.ifBlank { "default" }
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(source.toByteArray(Charsets.UTF_8))
                .take(12)
                .joinToString("") { "%02x".format(it) }
            return DBusPath("/org/aaxion_desk/track/$hash")
        }
    }

    private val started = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val stateRef = AtomicReference<MediaSessionMetadata?>(null)
    private val artworkRef = AtomicReference<String?>(null)

    @Volatile
    private var connection: DBusConnection? = null

    @Volatile
    private var ownedBusName: String? = null

    @Volatile
    private var lastPlaybackStatus: String = "Stopped"

    @Volatile
    private var lastMetadataKey: String = ""

    @Volatile
    private var lastVolume: Double = 1.0

    @Volatile
    private var lastRate: Double = 1.0

    @Volatile
    private var lastShuffle: Boolean = false

    @Volatile
    private var lastLoopStatus: String = "None"

    @Volatile
    private var lastCanGoNext: Boolean = false

    @Volatile
    private var lastCanGoPrev: Boolean = false

    private val exportedObject = object : MprisRootInterface, MprisPlayerInterface, Properties {
        override fun isRemote(): Boolean = false
        override fun getObjectPath(): String = OBJECT_PATH

        override fun Raise() {
            callbacksProvider()?.onRaiseWindow()
        }

        override fun Quit() = Unit

        override fun Next() {
            callbacksProvider()?.onNext()
        }

        override fun Previous() {
            callbacksProvider()?.onPrevious()
        }

        override fun Pause() {
            callbacksProvider()?.onPause()
        }

        override fun PlayPause() {
            callbacksProvider()?.onPlayPause()
        }

        override fun Stop() {
            callbacksProvider()?.onStop()
        }

        override fun Play() {
            callbacksProvider()?.onPlay()
        }

        override fun Seek(Offset: Long) {
            callbacksProvider()?.onSeekBy(Offset / 1000L)
        }

        override fun SetPosition(TrackId: DBusPath, Position: Long) {
            callbacksProvider()?.onSeekTo((Position / 1000L).coerceAtLeast(0L))
        }

        override fun OpenUri(Uri: String) = Unit

        @Suppress("UNCHECKED_CAST")
        override fun <A> Get(interfaceName: String, propertyName: String): A {
            val all = GetAll(interfaceName)
            val variant = all[propertyName] ?: Variant("", "s")
            return variant as A
        }

        override fun <A> Set(interfaceName: String, propertyName: String, value: A) {
            if (interfaceName != PLAYER_IFACE) return
            when (propertyName) {
                "Volume" -> (value as? Number)?.toDouble()?.let {
                    callbacksProvider()?.onSetVolume(it.coerceIn(0.0, 1.5))
                }
                "Rate" -> (value as? Number)?.toFloat()?.let {
                    callbacksProvider()?.onSetRate(it.coerceIn(0.25f, 4.0f))
                }
                "Shuffle" -> (value as? Boolean)?.let {
                    callbacksProvider()?.onSetShuffle(it)
                }
                "LoopStatus" -> (value as? String)?.let { loop ->
                    callbacksProvider()?.onSetRepeat(loop.equals("Track", ignoreCase = true) || loop.equals("Playlist", ignoreCase = true))
                }
            }
        }

        override fun GetAll(interfaceName: String): Map<String, Variant<*>> {
            return when (interfaceName) {
                ROOT_IFACE -> buildRootProperties()
                PLAYER_IFACE -> buildPlayerProperties(stateRef.get(), artworkRef.get())
                else -> emptyMap()
            }
        }
    }

    private fun ensureConnected(): DBusConnection? {
        if (closed.get()) return null
        connection?.let { return it }
        if (!started.compareAndSet(false, true)) return connection

        return runCatching {
            val conn = DBusConnectionBuilder.forSessionBus().withShared(false).build()
            val primaryName = preferredBusName
            val busName = try {
                conn.requestBusName(primaryName)
                primaryName
            } catch (_: Exception) {
                val fallback = "$preferredBusName.instance${ProcessHandle.current().pid()}"
                conn.requestBusName(fallback)
                fallback
            }
            conn.exportObject(OBJECT_PATH, exportedObject)
            ownedBusName = busName
            connection = conn
            conn
        }.getOrNull()
    }

    override fun update(metadata: MediaSessionMetadata?, localArtworkUri: String?) {
        if (closed.get()) return
        stateRef.set(metadata)
        artworkRef.set(localArtworkUri)

        val conn = ensureConnected() ?: return
        val newProps = buildPlayerProperties(metadata, localArtworkUri)
        val changed = linkedMapOf<String, Variant<*>>()

        val newStatus = playbackStatusString(metadata)
        if (newStatus != lastPlaybackStatus) {
            lastPlaybackStatus = newStatus
            newProps["PlaybackStatus"]?.let { changed["PlaybackStatus"] = it }
            newProps["CanPause"]?.let { changed["CanPause"] = it }
            newProps["CanSeek"]?.let { changed["CanSeek"] = it }
        }

        val artKey = localArtworkUri ?: metadata?.artworkUrl.orEmpty()
        val metadataKey = if (metadata == null || !metadata.isActive) {
            "NONE"
        } else {
            "${metadata.trackId}|${metadata.aaxionTrackId ?: 0L}|${metadata.title}|${metadata.subtitle}|${metadata.album}|${metadata.durationMs}|$artKey"
        }
        if (metadataKey != lastMetadataKey) {
            lastMetadataKey = metadataKey
            newProps["Metadata"]?.let { changed["Metadata"] = it }
            newProps["CanSeek"]?.let { changed["CanSeek"] = it }
        }

        val vol = (metadata?.volumeFraction ?: 1.0).coerceIn(0.0, 1.5)
        if (kotlin.math.abs(vol - lastVolume) > 0.005) {
            lastVolume = vol
            newProps["Volume"]?.let { changed["Volume"] = it }
        }

        val rate = (metadata?.speed ?: 1.0f).toDouble().coerceIn(0.25, 4.0)
        if (kotlin.math.abs(rate - lastRate) > 0.005) {
            lastRate = rate
            newProps["Rate"]?.let { changed["Rate"] = it }
        }

        val shuffle = metadata?.shuffle == true
        if (shuffle != lastShuffle) {
            lastShuffle = shuffle
            newProps["Shuffle"]?.let { changed["Shuffle"] = it }
        }

        val loopStatus = if (metadata?.repeatOne == true) "Track" else "None"
        if (loopStatus != lastLoopStatus) {
            lastLoopStatus = loopStatus
            newProps["LoopStatus"]?.let { changed["LoopStatus"] = it }
        }

        val canNext = metadata?.isActive == true && metadata.canGoNext
        if (canNext != lastCanGoNext) {
            lastCanGoNext = canNext
            newProps["CanGoNext"]?.let { changed["CanGoNext"] = it }
        }

        val canPrev = metadata?.isActive == true && metadata.canGoPrevious
        if (canPrev != lastCanGoPrev) {
            lastCanGoPrev = canPrev
            newProps["CanGoPrevious"]?.let { changed["CanGoPrevious"] = it }
        }

        if (changed.isNotEmpty()) {
            runCatching {
                conn.sendMessage(
                    Properties.PropertiesChanged(OBJECT_PATH, PLAYER_IFACE, changed, emptyList())
                )
            }
        }
    }

    override fun notifySeeked(positionMs: Long) {
        val conn = connection ?: return
        if (closed.get()) return
        runCatching {
            conn.sendMessage(MprisPlayerInterface.Seeked(OBJECT_PATH, positionMs.coerceAtLeast(0L) * 1000L))
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        val conn = connection
        connection = null
        if (conn != null) {
            runCatching { conn.unExportObject(OBJECT_PATH) }
            ownedBusName?.let { name -> runCatching { conn.releaseBusName(name) } }
            runCatching { conn.disconnect() }
        }
    }

    private fun playbackStatusString(metadata: MediaSessionMetadata?): String {
        if (metadata == null || !metadata.isActive) return "Stopped"
        return if (metadata.isPlaying) "Playing" else "Paused"
    }

    private fun buildRootProperties(): Map<String, Variant<*>> = mapOf(
        "CanQuit" to Variant(false, "b"),
        "Fullscreen" to Variant(false, "b"),
        "CanSetFullscreen" to Variant(false, "b"),
        "CanRaise" to Variant(true, "b"),
        "HasTrackList" to Variant(false, "b"),
        "Identity" to Variant("AaxionDesk", "s"),
        "DesktopEntry" to Variant("aaxion-desk", "s"),
        "SupportedUriSchemes" to Variant(listOf("http", "https"), "as"),
        "SupportedMimeTypes" to Variant(
            listOf("video/mp4", "video/x-matroska", "video/webm", "audio/mpeg", "audio/flac", "audio/ogg"),
            "as"
        )
    )

    private fun buildPlayerProperties(
        metadata: MediaSessionMetadata?,
        localArtworkUri: String?
    ): Map<String, Variant<*>> {
        val active = metadata != null && metadata.isActive
        val status = playbackStatusString(metadata)
        val durationUs = ((metadata?.durationMs ?: 0L).coerceAtLeast(0L)) * 1000L
        val positionUs = ((metadata?.positionMs ?: 0L).coerceAtLeast(0L)) * 1000L
        val rate = (metadata?.speed ?: 1.0f).toDouble().coerceIn(0.25, 4.0)
        val vol = (metadata?.volumeFraction ?: 1.0).coerceIn(0.0, 1.5)
        val shuffle = metadata?.shuffle == true
        val loop = if (metadata?.repeatOne == true) "Track" else "None"

        val metaMap = if (metadata == null || !metadata.isActive) {
            emptyMap()
        } else {
            linkedMapOf<String, Variant<*>>().apply {
                val numericTrackId = metadata.aaxionTrackId?.takeIf { it > 0L }
                val trackObj = if (numericTrackId != null) {
                    DBusPath("/org/aaxion_desk/track/$numericTrackId")
                } else {
                    toSafeTrackObjectPath(metadata.trackId.ifBlank { metadata.title })
                }
                put("mpris:trackid", Variant(trackObj, "o"))
                if (numericTrackId != null) {
                    put("aaxion:trackId", Variant(numericTrackId, "x"))
                }
                if (durationUs > 0L) {
                    put("mpris:length", Variant(durationUs, "x"))
                }
                put("xesam:title", Variant(metadata.title.ifBlank { "Aaxion Media" }, "s"))
                put("xesam:artist", Variant(listOf(metadata.subtitle.ifBlank { "AaxionDesk" }), "as"))
                put("xesam:album", Variant(metadata.album.ifBlank { "Aaxion Library" }, "s"))
                val art = localArtworkUri?.takeIf { it.isNotBlank() }
                    ?: metadata.artworkUrl?.takeIf { it.startsWith("file://", ignoreCase = true) }
                if (!art.isNullOrBlank()) {
                    put("mpris:artUrl", Variant(art, "s"))
                }
            }
        }

        return mapOf(
            "PlaybackStatus" to Variant(status, "s"),
            "LoopStatus" to Variant(loop, "s"),
            "Rate" to Variant(rate, "d"),
            "Shuffle" to Variant(shuffle, "b"),
            "Metadata" to Variant(metaMap, "a{sv}"),
            "Volume" to Variant(vol, "d"),
            "Position" to Variant(positionUs, "x"),
            "MinimumRate" to Variant(0.25, "d"),
            "MaximumRate" to Variant(4.0, "d"),
            "CanGoNext" to Variant(active && metadata!!.canGoNext, "b"),
            "CanGoPrevious" to Variant(active && metadata!!.canGoPrevious, "b"),
            "CanPlay" to Variant(active, "b"),
            "CanPause" to Variant(active && metadata!!.isPlaying, "b"),
            "CanSeek" to Variant(active && durationUs > 0L, "b"),
            "CanControl" to Variant(true, "b")
        )
    }
}
