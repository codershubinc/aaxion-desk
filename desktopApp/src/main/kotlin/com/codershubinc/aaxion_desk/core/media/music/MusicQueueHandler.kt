package com.codershubinc.aaxion_desk.core.media.music

/**
 * Stateless/pure queue manager for Music playback: tracks original unshuffled order,
 * shuffles upcoming tracks without interrupting the active track, and computes
 * next/previous/repeat-wrap transitions cleanly.
 */
class MusicQueueHandler {

    data class QueueSnapshot(
        val queue: List<AudioQueueItem> = emptyList(),
        val queueIndex: Int = -1,
        val isShuffle: Boolean = false,
        val isRepeat: Boolean = false
    ) {
        val activeTrack: AudioQueueItem?
            get() = queue.getOrNull(queueIndex)
    }

    private var unshuffledQueue: List<AudioQueueItem> = emptyList()
    private var snapshot: QueueSnapshot = QueueSnapshot()

    fun current(): QueueSnapshot = snapshot

    fun startQueue(
        items: List<AudioQueueItem>,
        startIndex: Int = 0,
        shuffle: Boolean = snapshot.isShuffle,
        repeat: Boolean = snapshot.isRepeat,
        allowInitialShuffle: Boolean = true
    ): QueueSnapshot {
        if (items.isEmpty()) return snapshot
        val orderedQueue = if (allowInitialShuffle) {
            unshuffledQueue = items
            if (shuffle && items.size > 1) {
                buildShuffledQueue(
                    items = items,
                    anchorIndex = startIndex,
                    keepAnchorFirst = startIndex > 0
                )
            } else {
                items
            }
        } else {
            if (unshuffledQueue.isEmpty()) {
                unshuffledQueue = items
            }
            items
        }
        val safeIdx = if (allowInitialShuffle && shuffle && startIndex > 0 && items.size > 1) {
            0
        } else {
            startIndex.coerceIn(0, orderedQueue.lastIndex)
        }
        snapshot = QueueSnapshot(
            queue = orderedQueue,
            queueIndex = safeIdx,
            isShuffle = shuffle,
            isRepeat = repeat
        )
        return snapshot
    }

    fun selectIndex(index: Int): QueueSnapshot {
        if (index !in snapshot.queue.indices) return snapshot
        snapshot = snapshot.copy(queueIndex = index)
        return snapshot
    }

    fun setShuffle(enabled: Boolean): QueueSnapshot {
        if (snapshot.queue.isEmpty()) {
            snapshot = snapshot.copy(isShuffle = enabled)
            return snapshot
        }
        if (snapshot.isShuffle == enabled) return snapshot

        snapshot = if (enabled) {
            if (unshuffledQueue.size != snapshot.queue.size) {
                unshuffledQueue = snapshot.queue
            }
            val currentItem = snapshot.activeTrack
            val reordered = if (currentItem != null && snapshot.queueIndex in snapshot.queue.indices) {
                buildShuffledQueue(
                    items = snapshot.queue,
                    anchorIndex = snapshot.queueIndex,
                    keepAnchorFirst = true
                )
            } else {
                snapshot.queue.shuffled()
            }
            snapshot.copy(
                queue = reordered,
                queueIndex = if (currentItem != null) 0 else snapshot.queueIndex,
                isShuffle = true
            )
        } else {
            val currentItem = snapshot.activeTrack
            val restored = unshuffledQueue.takeIf { it.isNotEmpty() } ?: snapshot.queue
            val matchedIdx = findMatchingTrackIndex(restored, currentItem)
            snapshot.copy(
                queue = restored,
                queueIndex = matchedIdx,
                isShuffle = false
            )
        }
        return snapshot
    }

    fun toggleShuffle(): QueueSnapshot = setShuffle(!snapshot.isShuffle)

    fun setRepeat(enabled: Boolean): QueueSnapshot {
        snapshot = snapshot.copy(isRepeat = enabled)
        return snapshot
    }

    fun toggleRepeat(): QueueSnapshot = setRepeat(!snapshot.isRepeat)

    fun advanceNext(): QueueSnapshot? {
        val nextIdx = computeNextIndex(snapshot) ?: return null
        if (snapshot.isShuffle && snapshot.queue.size > 1 && snapshot.queueIndex + 1 >= snapshot.queue.size) {
            val endingItem = snapshot.activeTrack
            var reshuffled = snapshot.queue.shuffled()
            if (endingItem != null && reshuffled.firstOrNull()?.rawPath == endingItem.rawPath) {
                reshuffled = reshuffled.drop(1) + reshuffled.first()
            }
            snapshot = snapshot.copy(queue = reshuffled, queueIndex = 0)
            return snapshot
        }
        snapshot = snapshot.copy(queueIndex = nextIdx)
        return snapshot
    }

    fun stepPrevious(): QueueSnapshot? {
        val prevIdx = computePreviousIndex(snapshot) ?: return null
        snapshot = snapshot.copy(queueIndex = prevIdx)
        return snapshot
    }

    fun updateTrackSubsPath(trackId: Long, subsPath: String): QueueSnapshot {
        if (subsPath.isBlank()) return snapshot
        unshuffledQueue = unshuffledQueue.map { item ->
            if (item.id == trackId) item.copy(subsPath = subsPath) else item
        }
        snapshot = snapshot.copy(
            queue = snapshot.queue.map { item ->
                if (item.id == trackId) item.copy(subsPath = subsPath) else item
            }
        )
        return snapshot
    }

    fun clear() {
        unshuffledQueue = emptyList()
        snapshot = QueueSnapshot()
    }

    companion object {
        fun computeNextIndex(snapshot: QueueSnapshot): Int? {
            val queue = snapshot.queue
            if (queue.isEmpty()) return null
            return when {
                snapshot.queueIndex + 1 < queue.size -> snapshot.queueIndex + 1
                snapshot.isRepeat || snapshot.isShuffle -> 0
                else -> null
            }
        }

        fun computePreviousIndex(snapshot: QueueSnapshot): Int? {
            val queue = snapshot.queue
            if (queue.isEmpty()) return null
            return when {
                snapshot.queueIndex > 0 -> snapshot.queueIndex - 1
                snapshot.isRepeat || snapshot.isShuffle -> queue.lastIndex
                else -> 0
            }
        }

        fun buildShuffledQueue(
            items: List<AudioQueueItem>,
            anchorIndex: Int = 0,
            keepAnchorFirst: Boolean = false
        ): List<AudioQueueItem> {
            if (items.size <= 1) return items
            if (!keepAnchorFirst || anchorIndex !in items.indices) {
                return items.shuffled()
            }
            val anchor = items[anchorIndex]
            val rest = items.filterIndexed { idx, _ -> idx != anchorIndex }.shuffled()
            return listOf(anchor) + rest
        }

        fun findMatchingTrackIndex(queue: List<AudioQueueItem>, target: AudioQueueItem?): Int {
            if (queue.isEmpty() || target == null) return 0
            val idx = queue.indexOfFirst { candidate ->
                (target.id != null && candidate.id == target.id) ||
                    (target.rawPath.isNotBlank() && candidate.rawPath == target.rawPath) ||
                    (target.streamUrl.isNotBlank() && candidate.streamUrl == target.streamUrl)
            }
            return if (idx >= 0) idx else 0
        }
    }
}
