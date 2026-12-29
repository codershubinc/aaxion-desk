package com.codershubinc.aaxion_desk.feature.drive

import com.codershubinc.aaxion_desk.core.data.OmdbMetadataCacheDb
import com.codershubinc.aaxion_desk.core.data.PreferencesStore
import com.codershubinc.aaxion_desk.core.data.TokenManager
import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.media.MediaDirectoryManager
import com.codershubinc.aaxion_desk.core.model.AccessibleDirDto
import com.codershubinc.aaxion_desk.core.model.FileItem
import com.codershubinc.aaxion_desk.core.model.StorageInfoResponse
import com.codershubinc.aaxion_desk.core.network.ApiErrorFormatter
import com.codershubinc.aaxion_desk.core.network.Fetcher
import com.codershubinc.aaxion_desk.core.network.OmdbClient
import com.codershubinc.aaxion_desk.core.upload.UploadManager
import com.codershubinc.aaxion_desk.core.file.DrivePathHelper
import com.codershubinc.aaxion_desk.feature.drive.state.DriveUiState
import com.codershubinc.aaxion_desk.feature.drive.state.FileCategory
import com.codershubinc.aaxion_desk.feature.drive.state.SortField
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.nio.file.Path

class DriveViewModel(
    private val scope: CoroutineScope,
    private val tokenManager: TokenManager,
    private val preferencesStore: PreferencesStore,
    val mediaDirectoryManager: MediaDirectoryManager,
    val omdbCacheDb: OmdbMetadataCacheDb,
    val omdbClient: OmdbClient,
    val uploadManager: UploadManager
) {
    private val _uiState = MutableStateFlow(
        DriveUiState(
            isGridView = preferencesStore.current.driveViewMode != "LIST",
            doubleClickToOpen = preferencesStore.current.doubleClickToOpen
        )
    )
    val uiState: StateFlow<DriveUiState> = _uiState.asStateFlow()

    private val _storageInfo = MutableStateFlow<StorageInfoResponse?>(null)
    val storageInfo: StateFlow<StorageInfoResponse?> = _storageInfo.asStateFlow()

    private val _isStorageLoading = MutableStateFlow(false)
    val isStorageLoading: StateFlow<Boolean> = _isStorageLoading.asStateFlow()

    private val backStack = ArrayDeque<String>()
    private val forwardStack = ArrayDeque<String>()
    private var selectionAnchorPath: String? = null
    private var gridColumnCount: Int = 1
    private var fetchJob: Job? = null
    private var initializedForUri: String? = null
    private val dirCacheLock = Any()
    private val directoryCache = object : LinkedHashMap<String, CachedDirectoryListing>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedDirectoryListing>?): Boolean =
            size > MAX_DIR_CACHE_ENTRIES
    }

    private data class CachedDirectoryListing(
        val files: List<FileItem>,
        val fetchedAtMs: Long
    )

    companion object {
        private const val MAX_DIR_CACHE_ENTRIES = 48
        private const val DIR_CACHE_TTL_MS = 60_000L
    }

    init {
        scope.launch {
            preferencesStore.preferences.collect { prefs ->
                _uiState.update { it.copy(doubleClickToOpen = prefs.doubleClickToOpen) }
            }
        }
        scope.launch {
            uploadManager.uploadCompletedEvents.collect { completed ->
                val targetNormalized = DrivePathHelper.normalizePath(completed.targetDir)
                synchronized(dirCacheLock) { directoryCache.remove(targetNormalized) }
                if (targetNormalized == DrivePathHelper.normalizePath(_uiState.value.currentPath)) {
                    refresh()
                }
            }
        }
    }

    fun ensureInitialized(serverUri: String) {
        if (serverUri.isBlank() || initializedForUri == serverUri) return
        initializedForUri = serverUri
        loadInitial(serverUri)
    }

    fun reset() {
        fetchJob?.cancel()
        fetchJob = null
        initializedForUri = null
        backStack.clear()
        forwardStack.clear()
        synchronized(dirCacheLock) { directoryCache.clear() }
        selectionAnchorPath = null
        _storageInfo.value = null
        _isStorageLoading.value = false
        _uiState.value = DriveUiState(
            isGridView = preferencesStore.current.driveViewMode != "LIST",
            doubleClickToOpen = preferencesStore.current.doubleClickToOpen
        )
    }

    fun loadInitial(serverUri: String) {
        refreshStorage(serverUri)
        backStack.clear()
        forwardStack.clear()
        scope.launch {
            val token = tokenManager.getAccessToken().orEmpty()
            var startPath = "/"
            val api = Fetcher.getInstance().getService(serverUri)
            val dirsRes = runCatching { api.getAccessibleDirs("Bearer $token") }.getOrNull()
            val dirsBody = dirsRes?.body()
            if (dirsRes?.isSuccessful == true && dirsBody != null) {
                if (dirsBody.rootPath.isNotBlank()) {
                    startPath = dirsBody.rootPath.trim()
                } else if (dirsBody.directories.isNotEmpty()) {
                    startPath = dirsBody.directories.first().path
                }
            } else {
                runCatching {
                    val res = api.getRootPath("Bearer $token")
                    if (res.isSuccessful) {
                        val root = res.body()?.rootPath?.trim().orEmpty()
                        if (root.isNotBlank()) startPath = root
                    }
                }
            }
            fetchFiles(startPath)
        }
    }

    fun refreshStorage(serverUri: String = tokenManager.getServerUri().orEmpty()) {
        if (serverUri.isBlank()) return
        val session = tokenManager.currentSession
        if (session != null && !session.isAdmin) {
            _storageInfo.value = null
            _isStorageLoading.value = false
            return
        }
        scope.launch {
            _isStorageLoading.value = true
            try {
                val token = tokenManager.getAccessToken().orEmpty()
                val res = Fetcher.getInstance().getService(serverUri).getStorageInfo("Bearer $token")
                if (res.isSuccessful) {
                    _storageInfo.value = res.body()
                }
            } catch (_: Exception) {
            } finally {
                _isStorageLoading.value = false
            }
        }
    }

    fun refresh() {
        fetchFiles(_uiState.value.currentPath, forceRefresh = true)
        refreshStorage()
    }

    fun fetchFiles(path: String, forceRefresh: Boolean = false) {
        val serverUri = tokenManager.getServerUri().orEmpty()
        if (serverUri.isBlank()) return
        val normalized = DrivePathHelper.normalizePath(path)

        val cachedListing = if (forceRefresh) {
            null
        } else {
            synchronized(dirCacheLock) { directoryCache[normalized] }
        }
        val isCacheFresh = cachedListing != null && (System.currentTimeMillis() - cachedListing.fetchedAtMs) in 0L until DIR_CACHE_TTL_MS

        fetchJob?.cancel()
        _uiState.update { state ->
            val directoryChanged = state.currentPath != normalized
            if (directoryChanged) {
                selectionAnchorPath = null
            }
            val resolvedType = mediaDirectoryManager.resolveDirectoryType(normalized)
            val baseFiles = cachedListing?.files ?: if (directoryChanged) emptyList() else state.files
            val updated = state.copy(
                currentPath = normalized,
                files = baseFiles,
                isLoading = cachedListing == null,
                errorMessage = null,
                currentDirectoryMediaType = resolvedType,
                canGoBack = canNavigateBack(normalized),
                canGoForward = forwardStack.isNotEmpty(),
                canNavigateUp = DrivePathHelper.canNavigateUp(normalized),
                selectedPaths = if (directoryChanged) emptySet() else state.selectedPaths,
                selectionFocusPath = if (directoryChanged) null else state.selectionFocusPath,
                isMultiSelectActive = if (directoryChanged) false else state.isMultiSelectActive
            )
            if (cachedListing != null) {
                val filtered = applyFilterAndSort(updated)
                val visiblePaths = filtered.mapTo(HashSet()) { it.rawPath }
                updated.copy(
                    filteredFiles = filtered,
                    selectedPaths = updated.selectedPaths.filterTo(LinkedHashSet()) { it in visiblePaths },
                    selectionFocusPath = updated.selectionFocusPath?.takeIf { it in visiblePaths }
                )
            } else {
                updated
            }
        }

        if (isCacheFresh) {
            val resolvedType = _uiState.value.currentDirectoryMediaType
            val cachedFiles = cachedListing?.files.orEmpty()
            if (resolvedType != DirectoryMediaType.NONE && cachedFiles.isNotEmpty()) {
                scope.launch { omdbClient.syncDirectory(cachedFiles, resolvedType) }
            }
            return
        }

        fetchJob = scope.launch {
            try {
                val token = tokenManager.getAccessToken().orEmpty()
                val res = Fetcher.getInstance().getService(serverUri).listFiles(normalized, "Bearer $token")
                if (res.isSuccessful) {
                    val raw = res.body().orEmpty()
                    synchronized(dirCacheLock) {
                        directoryCache[normalized] = CachedDirectoryListing(files = raw, fetchedAtMs = System.currentTimeMillis())
                    }
                    val resolvedType = mediaDirectoryManager.resolveDirectoryType(normalized)
                    _uiState.update { state ->
                        val updated = state.copy(
                            currentPath = normalized,
                            files = raw,
                            isLoading = false,
                            errorMessage = null,
                            currentDirectoryMediaType = resolvedType,
                            canGoBack = canNavigateBack(normalized),
                            canGoForward = forwardStack.isNotEmpty(),
                            canNavigateUp = DrivePathHelper.canNavigateUp(normalized)
                        )
                        val filtered = applyFilterAndSort(updated)
                        val visiblePaths = filtered.mapTo(HashSet()) { it.rawPath }
                        updated.copy(
                            filteredFiles = filtered,
                            selectedPaths = updated.selectedPaths.filterTo(LinkedHashSet()) { it in visiblePaths },
                            selectionFocusPath = updated.selectionFocusPath?.takeIf { it in visiblePaths }
                        )
                    }
                    if (resolvedType != DirectoryMediaType.NONE && raw.isNotEmpty()) {
                        launch { omdbClient.syncDirectory(raw, resolvedType) }
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = com.codershubinc.aaxion_desk.core.network.ApiErrorFormatter.formatRetrofitError(
                                response = res,
                                fallbackAction = "list_files",
                                fallbackMessage = res.message().ifBlank { "Failed to load directory" }
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to connect to server"
                    )
                }
            }
        }
    }

    private fun canNavigateBack(path: String): Boolean =
        backStack.isNotEmpty() || DrivePathHelper.canNavigateUp(path)

    fun navigateTo(path: String) {
        val target = DrivePathHelper.normalizePath(path)
        val curr = DrivePathHelper.normalizePath(_uiState.value.currentPath)
        if (curr == target) return

        if (backStack.lastOrNull() != curr) {
            backStack.addLast(curr)
        }
        forwardStack.clear()
        fetchFiles(target)
    }

    /**
     * Navigates to the previous directory in session history, falling back to the parent
     * directory if history is empty so Backspace / Alt+Left / Mouse Back always step back when possible.
     */
    fun navigateBack(): Boolean {
        val curr = DrivePathHelper.normalizePath(_uiState.value.currentPath)
        while (backStack.isNotEmpty() && backStack.last() == curr) {
            backStack.removeLast()
        }
        if (backStack.isNotEmpty()) {
            val prev = backStack.removeLast()
            if (forwardStack.lastOrNull() != curr) {
                forwardStack.addLast(curr)
            }
            fetchFiles(prev)
            return true
        }
        if (DrivePathHelper.canNavigateUp(curr)) {
            val parent = DrivePathHelper.getParentPath(curr)
            if (forwardStack.lastOrNull() != curr) {
                forwardStack.addLast(curr)
            }
            fetchFiles(parent)
            return true
        }
        return false
    }

    /**
     * Navigates forward to the next directory in session history (Alt+Right / Mouse Forward).
     */
    fun navigateForward(): Boolean {
        val curr = DrivePathHelper.normalizePath(_uiState.value.currentPath)
        while (forwardStack.isNotEmpty() && forwardStack.last() == curr) {
            forwardStack.removeLast()
        }
        if (forwardStack.isEmpty()) return false

        val next = forwardStack.removeLast()
        if (backStack.lastOrNull() != curr) {
            backStack.addLast(curr)
        }
        fetchFiles(next)
        return true
    }

    fun navigateUp(): Boolean {
        val curr = DrivePathHelper.normalizePath(_uiState.value.currentPath)
        if (!DrivePathHelper.canNavigateUp(curr)) return false

        val parent = DrivePathHelper.getParentPath(curr)
        while (backStack.isNotEmpty() && backStack.last() == curr) {
            backStack.removeLast()
        }
        if (backStack.lastOrNull() == parent) {
            backStack.removeLast()
            if (forwardStack.lastOrNull() != curr) {
                forwardStack.addLast(curr)
            }
        } else {
            if (backStack.lastOrNull() != curr) {
                backStack.addLast(curr)
            }
            forwardStack.clear()
        }
        fetchFiles(parent)
        return true
    }

    fun setSearchQuery(query: String) {
        _uiState.update { state ->
            val next = state.copy(searchQuery = query)
            val filtered = applyFilterAndSort(next)
            val visiblePaths = filtered.mapTo(HashSet()) { it.rawPath }
            next.copy(
                filteredFiles = filtered,
                selectedPaths = next.selectedPaths.filterTo(LinkedHashSet()) { it in visiblePaths }
            )
        }
    }

    fun setCategory(category: FileCategory) {
        _uiState.update { state ->
            val next = state.copy(selectedCategory = category)
            val filtered = applyFilterAndSort(next)
            val visiblePaths = filtered.mapTo(HashSet()) { it.rawPath }
            next.copy(
                filteredFiles = filtered,
                selectedPaths = next.selectedPaths.filterTo(LinkedHashSet()) { it in visiblePaths }
            )
        }
    }

    fun setSort(field: SortField, ascending: Boolean = _uiState.value.sortAscending) {
        _uiState.update { state ->
            val next = state.copy(sortField = field, sortAscending = ascending)
            next.copy(filteredFiles = applyFilterAndSort(next))
        }
    }

    fun toggleMultiSelectMode() {
        _uiState.update { state ->
            if (state.isMultiSelectActive) {
                selectionAnchorPath = null
                state.copy(isMultiSelectActive = false, selectedPaths = emptySet(), selectionFocusPath = null)
            } else {
                state.copy(isMultiSelectActive = true)
            }
        }
    }

    fun clearSelection() {
        selectionAnchorPath = null
        _uiState.update { it.copy(selectedPaths = emptySet(), selectionFocusPath = null, isMultiSelectActive = false) }
    }

    fun selectSingle(path: String) {
        selectionAnchorPath = path
        _uiState.update { state ->
            state.copy(selectedPaths = setOf(path), selectionFocusPath = path, isMultiSelectActive = false)
        }
    }

    fun toggleItemSelection(path: String, enterMultiSelect: Boolean = true) {
        _uiState.update { state ->
            val next = state.selectedPaths.toMutableSet()
            if (!next.add(path)) {
                next.remove(path)
            } else {
                selectionAnchorPath = path
            }
            val active = if (enterMultiSelect) true else state.isMultiSelectActive || next.size > 1
            state.copy(
                selectedPaths = next,
                selectionFocusPath = if (path in next) path else next.lastOrNull(),
                isMultiSelectActive = active
            )
        }
    }

    fun selectRangeTo(targetPath: String) {
        _uiState.update { state ->
            val list = state.filteredFiles
            val targetIdx = list.indexOfFirst { it.rawPath == targetPath }
            if (targetIdx == -1) return@update state
            val anchor = selectionAnchorPath ?: state.selectedPaths.firstOrNull()
            val anchorIdx = if (anchor != null) list.indexOfFirst { it.rawPath == anchor } else -1
            val rangePaths = if (anchorIdx == -1) {
                selectionAnchorPath = targetPath
                setOf(targetPath)
            } else {
                val start = minOf(anchorIdx, targetIdx)
                val end = maxOf(anchorIdx, targetIdx)
                list.subList(start, end + 1).mapTo(LinkedHashSet()) { it.rawPath }
            }
            state.copy(
                selectedPaths = state.selectedPaths + rangePaths,
                selectionFocusPath = targetPath,
                isMultiSelectActive = true
            )
        }
    }

    fun selectAllFiltered() {
        _uiState.update { state ->
            val allPaths = state.filteredFiles.mapTo(LinkedHashSet()) { it.rawPath }
            if (allPaths.isEmpty()) return@update state
            selectionAnchorPath = state.filteredFiles.firstOrNull()?.rawPath
            state.copy(
                selectedPaths = allPaths,
                selectionFocusPath = state.filteredFiles.lastOrNull()?.rawPath,
                isMultiSelectActive = true
            )
        }
    }

    fun setMultiSelection(paths: Set<String>) {
        if (paths.isNotEmpty()) {
            selectionAnchorPath = paths.last()
        }
        _uiState.update { state ->
            state.copy(
                selectedPaths = paths,
                selectionFocusPath = paths.lastOrNull(),
                isMultiSelectActive = paths.isNotEmpty() || state.isMultiSelectActive
            )
        }
    }

    fun setGridColumnCount(columns: Int) {
        gridColumnCount = maxOf(1, columns)
    }

    /**
     * Moves active selection cursor via arrow keys; when [extendSelection] is true (Shift+Arrow),
     * grows or shrinks the contiguous range relative to the anchor just like a desktop file explorer.
     */
    fun moveSelectionByArrow(deltaX: Int, deltaY: Int, extendSelection: Boolean): Boolean {
        val state = _uiState.value
        val list = state.filteredFiles
        if (list.isEmpty()) return false

        val cols = if (state.isGridView) maxOf(1, gridColumnCount) else 1
        val currentPath = state.selectionFocusPath ?: state.selectedPaths.lastOrNull()
        val currentIndex = if (currentPath != null) list.indexOfFirst { it.rawPath == currentPath } else -1

        val nextIndex = if (currentIndex == -1) {
            0
        } else {
            when {
                deltaX != 0 -> (currentIndex + deltaX).coerceIn(0, list.lastIndex)
                deltaY < 0 -> {
                    val currentRow = currentIndex / cols
                    if (currentRow == 0) currentIndex else (currentIndex - cols).coerceAtLeast(0)
                }
                deltaY > 0 -> {
                    val currentRow = currentIndex / cols
                    val lastRow = list.lastIndex / cols
                    if (currentRow >= lastRow) currentIndex else (currentIndex + cols).coerceAtMost(list.lastIndex)
                }
                else -> currentIndex
            }
        }

        val targetPath = list[nextIndex].rawPath
        if (!extendSelection) {
            selectionAnchorPath = targetPath
            _uiState.update {
                it.copy(
                    selectedPaths = setOf(targetPath),
                    selectionFocusPath = targetPath,
                    isMultiSelectActive = false
                )
            }
            return true
        }

        val anchorCandidate = if (currentIndex == -1) {
            targetPath
        } else {
            selectionAnchorPath ?: list[currentIndex].rawPath
        }
        val anchorIdx = list.indexOfFirst { it.rawPath == anchorCandidate }.let {
            if (it == -1) (if (currentIndex == -1) nextIndex else currentIndex) else it
        }
        val resolvedAnchorPath = list[anchorIdx].rawPath
        selectionAnchorPath = resolvedAnchorPath
        val start = minOf(anchorIdx, nextIndex)
        val end = maxOf(anchorIdx, nextIndex)
        val range = list.subList(start, end + 1).mapTo(LinkedHashSet()) { it.rawPath }

        _uiState.update {
            it.copy(
                selectedPaths = range,
                selectionFocusPath = targetPath,
                isMultiSelectActive = true
            )
        }
        return true
    }

    fun toggleSortDirection() {
        setSort(_uiState.value.sortField, !_uiState.value.sortAscending)
    }

    fun toggleViewMode() {
        val newGrid = !_uiState.value.isGridView
        preferencesStore.setDriveViewMode(if (newGrid) "GRID" else "LIST")
        _uiState.update { it.copy(isGridView = newGrid) }
    }

    fun setDirectoryMediaType(path: String, type: DirectoryMediaType) {
        mediaDirectoryManager.setDirectoryType(path, type)
        val curr = _uiState.value.currentPath
        val resolved = mediaDirectoryManager.resolveDirectoryType(curr)
        _uiState.update { it.copy(currentDirectoryMediaType = resolved) }
        if (resolved != DirectoryMediaType.NONE && _uiState.value.files.isNotEmpty()) {
            scope.launch { omdbClient.syncDirectory(_uiState.value.files, resolved) }
        }
    }

    suspend fun createDirectory(folderName: String): String? {
        val clean = folderName.trim().trim('/')
        if (clean.isBlank()) return "Folder name cannot be empty."
        val curr = _uiState.value.currentPath
        val target = if (curr.endsWith('/')) "$curr$clean" else "$curr/$clean"
        val serverUri = tokenManager.getServerUri().orEmpty()
        val token = tokenManager.getAccessToken().orEmpty()
        return try {
            val res = Fetcher.getInstance().getService(serverUri).createDirectory(target, "Bearer $token")
            if (res.isSuccessful || res.code() == 201) {
                synchronized(dirCacheLock) { directoryCache.remove(DrivePathHelper.normalizePath(curr)) }
                fetchFiles(curr, forceRefresh = true)
                null
            } else {
                ApiErrorFormatter.formatRetrofitError(
                    response = res,
                    fallbackAction = "create_dir",
                    fallbackMessage = "Failed to create folder."
                )
            }
        } catch (e: Exception) {
            e.localizedMessage ?: "Failed to create folder."
        }
    }

    fun enqueueUploads(paths: List<Path>) {
        val serverUri = tokenManager.getServerUri().orEmpty()
        val token = tokenManager.getAccessToken().orEmpty()
        if (serverUri.isBlank() || paths.isEmpty()) return
        uploadManager.enqueueFiles(
            paths = paths,
            targetDir = _uiState.value.currentPath,
            serverUri = serverUri,
            token = token
        )
    }

    private fun applyFilterAndSort(state: DriveUiState): List<FileItem> {
        var list = state.files
        if (state.searchQuery.isNotBlank()) {
            list = list.filter { it.name.contains(state.searchQuery, ignoreCase = true) }
        }
        list = when (state.selectedCategory) {
            FileCategory.ALL -> list
            FileCategory.VIDEOS -> list.filter { it.isDir || it.isVideo }
            FileCategory.AUDIO -> list.filter { it.isDir || it.isAudio }
            FileCategory.IMAGES -> list.filter { it.isDir || it.isImage }
            FileCategory.DOCUMENTS -> list.filter { it.isDir || it.isDoc }
        }
        val base = compareByDescending<FileItem> { it.isDir }
        val comparator = when (state.sortField) {
            SortField.NAME -> if (state.sortAscending) base.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            else base.thenByDescending(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortField.SIZE -> if (state.sortAscending) base.thenBy { it.size } else base.thenByDescending { it.size }
            SortField.TYPE -> if (state.sortAscending) {
                base.thenBy { it.extension }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            } else {
                base.thenByDescending { it.extension }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            }
        }
        return list.sortedWith(comparator)
    }
}
