package app.local.nomedia.viewmodel

import android.app.Application
import android.content.Context
import android.os.Environment
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.local.nomedia.R
import app.local.nomedia.data.FolderEntry
import app.local.nomedia.data.NomediaException
import app.local.nomedia.data.NomediaScanner
import app.local.nomedia.data.TreeRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface UiText {
    data class StringResource(
        @StringRes val resId: Int,
        val args: List<Any> = emptyList(),
    ) : UiText

    data class DynamicString(val value: String) : UiText

    fun asString(context: Context): String = when (this) {
        is StringResource -> if (args.isEmpty()) {
            context.getString(resId)
        } else {
            context.getString(resId, *args.toTypedArray())
        }
        is DynamicString -> value
    }
}

enum class NomediaTab(@StringRes val labelRes: Int) {
    TREE(R.string.tab_tree),
    MEDIA(R.string.tab_media),
    HIDDEN(R.string.tab_hidden),
}

data class NomediaUiState(
    val hasPermission: Boolean = Environment.isExternalStorageManager(),
    val isScanning: Boolean = false,
    val selectedTab: NomediaTab = NomediaTab.TREE,
    val searchQuery: String = "",
    val scannedFolders: List<FolderEntry> = emptyList(),
    val childrenMap: Map<String, List<FolderEntry>> = emptyMap(),
    val expandedPaths: Set<String> = emptySet(),
    val statusMessage: UiText? = null,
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

    private var scanJob: Job? = null
    private val toggleMutex = Mutex()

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
        scanJob?.cancel()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            _uiState.update { it.copy(isScanning = true) }
            try {
                val snapshot = NomediaScanner.scanMediaTree()
                val validExpanded = _uiState.value.expandedPaths.filter { it in snapshot.treeChildren }.toSet()
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        scannedFolders = snapshot.flatFolders,
                        childrenMap = snapshot.treeChildren,
                        expandedPaths = validExpanded,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                val self = coroutineContext[Job]
                if (scanJob === self) {
                    scanJob = null
                    _uiState.update { it.copy(isScanning = false) }
                }
            }
        }
        scanJob = job
        job.start()
    }

    fun toggleExpand(entry: FolderEntry) {
        if (!entry.hasSubdirs) return
        val path = entry.path
        _uiState.update { state ->
            val next = if (path in state.expandedPaths) {
                state.expandedPaths - path
            } else {
                state.expandedPaths + path
            }
            state.copy(expandedPaths = next)
        }
    }

    fun toggleNomedia(entry: FolderEntry, enable: Boolean) {
        viewModelScope.launch {
            toggleMutex.withLock {
                val isProtectedRoot = NomediaScanner.isProtectedRootDir(entry.relativePath)
                if (isProtectedRoot && entry.hasSubdirs) {
                    val result = if (enable) {
                        NomediaScanner.setNomediaOnSubdirs(getApplication(), entry.path)
                    } else {
                        NomediaScanner.clearNomediaRecursive(getApplication(), entry.path)
                    }
                    result.fold(
                        onSuccess = {
                            val msg = UiText.StringResource(
                                resId = if (enable) {
                                    R.string.status_subdirs_hidden
                                } else {
                                    R.string.status_subdirs_shown
                                },
                                args = listOf(entry.name),
                            )
                            _uiState.update { it.copy(statusMessage = msg) }
                            refreshAll()
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            _uiState.update { it.copy(statusMessage = err.toStatusMessage()) }
                        },
                    )
                    return@withLock
                }
                if (isProtectedRoot && !entry.hasSubdirs && enable) {
                    _uiState.update {
                        it.copy(
                            statusMessage = UiText.StringResource(
                                R.string.status_protected_root_no_subdirs,
                            ),
                        )
                    }
                    return@withLock
                }
                if (!enable && !entry.hasNomedia && entry.allChildrenHidden) {
                    val result = NomediaScanner.clearNomediaRecursive(getApplication(), entry.path)
                    result.fold(
                        onSuccess = {
                            _uiState.update {
                                it.copy(
                                    statusMessage = UiText.StringResource(
                                        resId = R.string.status_folder_shown,
                                        args = listOf(entry.name),
                                    ),
                                )
                            }
                            refreshAll()
                        },
                        onFailure = { err ->
                            if (err is CancellationException) throw err
                            _uiState.update { it.copy(statusMessage = err.toStatusMessage()) }
                        },
                    )
                    return@withLock
                }
                val result = NomediaScanner.setNomedia(getApplication(), entry.path, enable)
                result.fold(
                    onSuccess = {
                        val msg = UiText.StringResource(
                            resId = if (enable) {
                                R.string.status_folder_hidden
                            } else {
                                R.string.status_folder_shown
                            },
                            args = listOf(entry.name),
                        )
                        _uiState.update { it.copy(statusMessage = msg) }
                        refreshAll()
                    },
                    onFailure = { err ->
                        if (err is CancellationException) throw err
                        _uiState.update { it.copy(statusMessage = err.toStatusMessage()) }
                    },
                )
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun Throwable.toStatusMessage(): UiText = when (this) {
        is NomediaException -> UiText.StringResource(messageRes, formatArgs)
        else -> message?.takeIf { it.isNotBlank() }?.let(UiText::DynamicString)
            ?: UiText.StringResource(R.string.status_operation_failed)
    }
}
