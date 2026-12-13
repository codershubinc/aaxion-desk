package com.codershubinc.aaxion_desk.core.upload

import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.data.UploadRepository
import com.codershubinc.aaxion_desk.core.data.UploadStepResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

class UploadManager(
    private val tokenManager: TokenManager,
    private val repository: UploadRepository = UploadRepository(),
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
) {
    private val _tasks = MutableStateFlow<List<UploadTask>>(emptyList())
    val tasks: StateFlow<List<UploadTask>> = _tasks.asStateFlow()

    private val _hasActiveUploads = MutableStateFlow(false)
    val hasActiveUploads: StateFlow<Boolean> = _hasActiveUploads.asStateFlow()

    private val _activeSpeed = MutableStateFlow(0L)
    val activeSpeed: StateFlow<Long> = _activeSpeed.asStateFlow()

    private val _uploadCompletedEvents = MutableSharedFlow<UploadTask>(extraBufferCapacity = 32)
    val uploadCompletedEvents: SharedFlow<UploadTask> = _uploadCompletedEvents.asSharedFlow()

    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
    private val queue = Channel<UploadTask>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (task in queue) {
                if (cancelledIds.contains(task.id)) continue
                processTask(task)
            }
        }
    }

    fun enqueueFiles(
        paths: List<Path>,
        targetDir: String,
        serverUri: String,
        token: String
    ) {
        val newTasks = paths.filter { Files.exists(it) && Files.isRegularFile(it) }.map { path ->
            UploadTask(
                name = path.fileName.toString(),
                localPath = path.toAbsolutePath().toString(),
                sizeBytes = runCatching { Files.size(path) }.getOrDefault(0L),
                targetDir = targetDir,
                serverUri = serverUri,
                token = token
            )
        }
        if (newTasks.isEmpty()) return
        _tasks.update { it + newTasks }
        updateActiveFlag()
        newTasks.forEach { queue.trySend(it) }
    }

    fun cancelTask(taskId: String) {
        cancelledIds.add(taskId)
        updateTask(taskId) { it.copy(status = UploadStatus.CANCELLED, speedBytesPerSec = 0L) }
        updateActiveFlag()
    }

    fun clearFinished() {
        _tasks.update { list ->
            list.filter { it.status == UploadStatus.QUEUED || it.status == UploadStatus.UPLOADING }
        }
        updateActiveFlag()
    }

    private suspend fun processTask(task: UploadTask) {
        updateTask(task.id) { it.copy(status = UploadStatus.UPLOADING, errorMessage = null) }
        updateActiveFlag()

        val activeToken = tokenManager.getAccessToken() ?: task.token
        val result = repository.uploadWithRouting(
            task = task,
            token = activeToken,
            isCancelled = { cancelledIds.contains(task.id) },
            onProgress = { uploaded, speed ->
                _activeSpeed.value = speed
                updateTask(task.id) { it.copy(bytesUploaded = uploaded, speedBytesPerSec = speed) }
            },
            onSuccess = { effectiveSize ->
                updateTask(task.id) {
                    it.copy(
                        status = UploadStatus.SUCCESS,
                        bytesUploaded = effectiveSize,
                        sizeBytes = effectiveSize,
                        speedBytesPerSec = 0L
                    )
                }
                _tasks.value.firstOrNull { it.id == task.id }?.let { _uploadCompletedEvents.tryEmit(it) }
            },
            onFailure = { _, message ->
                if (!cancelledIds.contains(task.id)) {
                    updateTask(task.id) {
                        it.copy(status = UploadStatus.FAILED, speedBytesPerSec = 0L, errorMessage = message)
                    }
                }
            }
        )
        if (result is UploadStepResult.Success || cancelledIds.contains(task.id)) {
            _activeSpeed.value = 0L
        }
        updateActiveFlag()
    }

    private fun updateTask(id: String, transform: (UploadTask) -> UploadTask) {
        _tasks.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    private fun updateActiveFlag() {
        _hasActiveUploads.value = _tasks.value.any {
            it.status == UploadStatus.QUEUED || it.status == UploadStatus.UPLOADING
        }
    }
}
