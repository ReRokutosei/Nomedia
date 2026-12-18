package app.local.nomedia.viewmodel

import android.app.Application
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.local.nomedia.data.FolderEntry
import app.local.nomedia.data.NomediaScanner
import app.local.nomedia.data.TreeRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class NomediaTab(val label: String) {
    TREE("目录树"),
    MEDIA("含媒体"),
    HIDDEN("已隐藏"),
}

data class NomediaUiState(
    val hasPermission: Boolean = Environment.isExternalStorageManager(),
    val isScanning: Boolean = false,
    val selectedTab: NomediaTab = NomediaTab.TREE,
    val searchQuery: String = "",
    val scannedFolders: List<FolderEntry> = emptyList(),
    val childrenMap: Map<String, List<FolderEntry>> = emptyMap(),
    val expandedPaths: Set<String> = emptySet(),
    val statusMessage: String? = null,
) {
    fun buildVisibleTreeRows(): List<TreeRow> {
        val rootPath = NomediaScanner.storageRoot().absolutePath
        val out = ArrayList<TreeRow>()

        fun appendChildren(parentPath: String, depth: Int, ancestorHidden: Boolean) {
            val kids = childrenMap[parentPath] ?: return
            for (child in kids) {
                val effectiveEntry = child.copy(inheritedHidden = ancestorHidden && !child.hasNomedia)
                val expanded = child.path in expandedPaths
                out.add(TreeRow(entry = effectiveEntry, depth = depth, isExpanded = expanded))
                if (expanded) {
                    appendChildren(
                        parentPath = child.path,
                        depth = depth + 1,
                        ancestorHidden = ancestorHidden || child.hasNomedia,
                    )
                }
            }
        }

        appendChildren(rootPath, depth = 0, ancestorHidden = false)
        return out
    }
}

class NomediaViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(NomediaUiState())
    val uiState: StateFlow<NomediaUiState> = _uiState.asStateFlow()

    init {
        if (_uiState.value.hasPermission) {
            refreshAll()
        }
    }

    fun onPermissionRecheck() {
        val granted = Environment.isExternalStorageManager()
        val prev = _uiState.value.hasPermission
        _uiState.update { it.copy(hasPermission = granted) }
        if (granted && (!prev || _uiState.value.childrenMap.isEmpty())) {
            refreshAll()
        }
    }

    fun selectTab(tab: NomediaTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun collapseAll() {
        _uiState.update { it.copy(expandedPaths = emptySet()) }
    }

    fun refreshAll() {
        if (!_uiState.value.hasPermission) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, statusMessage = null) }
            val rootPath = NomediaScanner.storageRoot().absolutePath
            val scanned = NomediaScanner.scanAllFolders()

            val pathsToLoad = buildSet {
                add(rootPath)
                addAll(_uiState.value.expandedPaths)
            }
            val refreshedMap = LinkedHashMap<String, List<FolderEntry>>()
            for (p in pathsToLoad) {
                val f = File(p)
                if (f.exists() && f.isDirectory) {
                    refreshedMap[p] = NomediaScanner.listChildren(f)
                }
            }

            _uiState.update {
                it.copy(
                    isScanning = false,
                    scannedFolders = scanned,
                    childrenMap = refreshedMap,
                )
            }
        }
    }

    fun toggleExpand(entry: FolderEntry) {
        if (!entry.hasSubdirs) return
        val path = entry.path
        val currentlyExpanded = path in _uiState.value.expandedPaths
        if (currentlyExpanded) {
            _uiState.update { it.copy(expandedPaths = it.expandedPaths - path) }
            return
        }
        viewModelScope.launch {
            val loaded = _uiState.value.childrenMap[path] ?: NomediaScanner.listChildren(File(path))
            _uiState.update {
                it.copy(
                    childrenMap = it.childrenMap + (path to loaded),
                    expandedPaths = it.expandedPaths + path,
                )
            }
        }
    }

    fun toggleNomedia(entry: FolderEntry, enable: Boolean) {
        viewModelScope.launch {
            val result = NomediaScanner.setNomedia(getApplication(), entry.path, enable)
            result.fold(
                onSuccess = {
                    val msg = if (enable) "已隐藏: ${entry.relativePath}" else "已恢复显示: ${entry.relativePath}"
                    _uiState.update { it.copy(statusMessage = msg) }
                    refreshAll()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(statusMessage = "操作失败: ${err.message}") }
                },
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
