package com.codershubinc.aaxion_desk.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class DiscoveryLogLevel {
    INFO,
    WARN
}

data class DiscoveryLogEntry(
    val id: Long,
    val timestamp: String,
    val tag: String,
    val level: DiscoveryLogLevel,
    val message: String
)

object DiscoveryLog {
    private const val MAX_ENTRIES = 200
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    private val lock = Any()
    private val buffer = ArrayDeque<DiscoveryLogEntry>(MAX_ENTRIES + 1)
    private var nextId = 1L

    private val _entries = MutableStateFlow<List<DiscoveryLogEntry>>(emptyList())
    val entries: StateFlow<List<DiscoveryLogEntry>> = _entries.asStateFlow()

    fun info(tag: String, message: String) {
        append(DiscoveryLogLevel.INFO, tag, message)
    }

    fun warn(tag: String, message: String) {
        append(DiscoveryLogLevel.WARN, tag, message)
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _entries.value = emptyList()
        }
    }

    private fun append(level: DiscoveryLogLevel, tag: String, message: String) {
        val ts = LocalTime.now().format(timeFormatter)
        val formattedLine = if (level == DiscoveryLogLevel.WARN) {
            "[$ts] [$tag] WARN: $message"
        } else {
            "[$ts] [$tag] $message"
        }
        if (level == DiscoveryLogLevel.WARN) {
            System.err.println(formattedLine)
        } else {
            println(formattedLine)
        }

        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(
                DiscoveryLogEntry(
                    id = nextId++,
                    timestamp = ts,
                    tag = tag,
                    level = level,
                    message = message
                )
            )
            _entries.value = buffer.toList()
        }
    }
}
