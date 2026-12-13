package com.codershubinc.aaxion_desk.feature.drive.state

import com.codershubinc.aaxion_desk.core.media.DirectoryMediaType
import com.codershubinc.aaxion_desk.core.model.FileItem

enum class FileCategory {
    ALL, VIDEOS, AUDIO, IMAGES, DOCUMENTS
}

enum class SortField(val displayName: String) {
    NAME("Name"),
    SIZE("Size"),
    TYPE("Type")
}

data class DriveUiState(
    val currentPath: String = "/",
    val files: List<FileItem> = emptyList(),
    val filteredFiles: List<FileItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val selectedItem: FileItem? = null,
    val selectedCategory: FileCategory = FileCategory.ALL,
    val sortField: SortField = SortField.NAME,
    val sortAscending: Boolean = true,
    val currentDirectoryMediaType: DirectoryMediaType = DirectoryMediaType.NONE,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val canNavigateUp: Boolean = false,
    val isGridView: Boolean = true,
    val doubleClickToOpen: Boolean = true,
    val selectedPaths: Set<String> = emptySet(),
    val selectionFocusPath: String? = null,
    val isMultiSelectActive: Boolean = false
)
