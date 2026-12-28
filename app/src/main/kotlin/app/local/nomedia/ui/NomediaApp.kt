package app.local.nomedia.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.local.nomedia.BuildConfig
import app.local.nomedia.R
import app.local.nomedia.data.FolderEntry
import app.local.nomedia.data.NomediaScanner
import app.local.nomedia.data.TreeRow
import app.local.nomedia.viewmodel.NomediaTab
import app.local.nomedia.viewmodel.NomediaViewModel
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.FolderFill
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun NomediaApp(viewModel: NomediaViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onPermissionRecheck()
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg.asString(context), Toast.LENGTH_SHORT).show()
        viewModel.clearStatusMessage()
    }

    val hiddenCount = remember(state.scannedFolders) {
        state.scannedFolders.count { it.hasNomedia }
    }
    val mediaCount = remember(state.scannedFolders) {
        state.scannedFolders.count { it.directMediaCount > 0 }
    }
    val subtitle = when {
        !state.hasPermission -> stringResource(R.string.subtitle_no_permission)
        state.isScanning -> stringResource(R.string.subtitle_scanning)
        else -> stringResource(R.string.subtitle_stats, hiddenCount, mediaCount)
    }

    var showInfoDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            SmallTopAppBar(
                title = stringResource(R.string.app_name),
                subtitle = subtitle,
                actions = {
                    if (state.hasPermission) {
                        IconButton(
                            onClick = { viewModel.refreshAll() },
                            enabled = !state.isScanning,
                        ) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                                contentDescription = stringResource(R.string.action_refresh),
                                tint = MiuixTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    IconButton(onClick = { showInfoDialog = true }) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Info),
                            contentDescription = stringResource(R.string.action_about),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (!state.hasPermission) {
            PermissionPrompt(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                onRequestPermission = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    )
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                        }.onFailure {
                            Toast.makeText(
                                context,
                                context.getString(R.string.error_open_permission_settings),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
            )
        } else {
            val query = state.searchQuery.trim()
            val treeRows = remember(state.childrenMap, state.expandedPaths, query) {
                if (query.isEmpty()) {
                    state.buildVisibleTreeRows()
                } else {
                    val rootPath = NomediaScanner.storageRoot().absolutePath
                    val matches = ArrayList<TreeRow>()
                    fun collectMatches(parentPath: String, depth: Int, ancestorHidden: Boolean) {
                        val kids = state.childrenMap[parentPath] ?: return
                        for (child in kids) {
                            val effectiveEntry = child.copy(inheritedHidden = ancestorHidden && !child.hasNomedia)
                            if (
                                effectiveEntry.name.contains(query, ignoreCase = true) ||
                                effectiveEntry.relativePath.contains(query, ignoreCase = true)
                            ) {
                                matches.add(
                                    TreeRow(
                                        entry = effectiveEntry,
                                        depth = depth,
                                        isExpanded = effectiveEntry.path in state.expandedPaths,
                                    ),
                                )
                            }
                            collectMatches(
                                parentPath = child.path,
                                depth = depth + 1,
                                ancestorHidden = ancestorHidden || child.hasNomedia,
                            )
                        }
                    }
                    collectMatches(rootPath, depth = 0, ancestorHidden = false)
                    matches
                }
            }
            val flatEntries = remember(state.selectedTab, state.scannedFolders, query) {
                val base = when (state.selectedTab) {
                    NomediaTab.MEDIA -> state.scannedFolders.filter { it.directMediaCount > 0 }
                    NomediaTab.HIDDEN -> state.scannedFolders.filter { it.hasNomedia }
                    NomediaTab.TREE -> emptyList()
                }
                if (query.isEmpty()) {
                    base
                } else {
                    base.filter {
                        it.name.contains(query, ignoreCase = true) ||
                            it.relativePath.contains(query, ignoreCase = true)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                    start = 12.dp,
                    end = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "tabs") {
                    TabRow(
                        tabs = NomediaTab.entries.map { stringResource(it.labelRes) },
                        selectedTabIndex = state.selectedTab.ordinal,
                        onTabSelected = { idx -> viewModel.selectTab(NomediaTab.entries[idx]) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                item(key = "search") {
                    TextField(
                        value = state.searchQuery,
                        onValueChange = { viewModel.updateSearch(it) },
                        label = stringResource(R.string.search_folders_hint),
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = if (state.searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { viewModel.updateSearch("") }) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )
                }

                if (state.selectedTab == NomediaTab.TREE) {
                    if (state.expandedPaths.isNotEmpty()) {
                        item(key = "tree_actions") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    text = stringResource(R.string.action_collapse_all),
                                    onClick = { viewModel.collapseAll() },
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    if (state.isScanning && treeRows.isEmpty()) {
                        item(key = "tree_loading") { LoadingBox() }
                    } else if (treeRows.isEmpty()) {
                        item(key = "tree_empty") { EmptyBox() }
                    } else {
                        items(
                            items = treeRows,
                            key = { "tree_${it.entry.path}" },
                        ) { row ->
                            TreeFolderCard(
                                row = row,
                                onToggleExpand = { viewModel.toggleExpand(row.entry) },
                                onToggleNomedia = { enabled -> viewModel.toggleNomedia(row.entry, enabled) },
                            )
                        }
                    }
                } else {
                    if (state.isScanning && flatEntries.isEmpty()) {
                        item(key = "flat_loading") { LoadingBox() }
                    } else if (flatEntries.isEmpty()) {
                        item(key = "flat_empty") { EmptyBox() }
                    } else {
                        items(
                            items = flatEntries,
                            key = { "flat_${it.path}" },
                        ) { entry ->
                            FlatFolderCard(
                                entry = entry,
                                onToggle = { enabled -> viewModel.toggleNomedia(entry, enabled) },
                            )
                        }
                    }
                }
            }
        }

        OverlayDialog(
            show = showInfoDialog,
            title = stringResource(R.string.app_name),
            summary = stringResource(R.string.info_version, BuildConfig.VERSION_NAME),
            onDismissRequest = { showInfoDialog = false },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            showInfoDialog = false
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://www.magnific.com/icon/squirrel_8311343"),
                                    ),
                                )
                            }
                        }
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.info_app_icon),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = stringResource(R.string.info_icon_credit_author),
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }

                TextButton(
                    text = stringResource(R.string.action_ok),
                    onClick = { showInfoDialog = false },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun TreeFolderCard(
    row: TreeRow,
    onToggleExpand: () -> Unit,
    onToggleNomedia: (Boolean) -> Unit,
) {
    val entry = row.entry
    val indent = (row.depth.coerceAtMost(6) * 18).dp
    val arrowRotation by animateFloatAsState(
        targetValue = if (row.isExpanded) 90f else 0f,
        label = "expand_arrow",
    )

    val subtitle = listOfNotNull(
        if (entry.totalMediaCount > 0) {
            stringResource(R.string.folder_media_count, entry.totalMediaCount)
        } else {
            null
        },
        if (entry.allChildrenHidden) stringResource(R.string.folder_subfolders_hidden) else null,
        if (entry.inheritedHidden) stringResource(R.string.folder_parent_hidden) else null,
    ).joinToString("  ")

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = entry.hasSubdirs, onClick = onToggleExpand)
                .padding(start = 8.dp + indent, end = 14.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (entry.hasSubdirs) {
                Box(
                    modifier = Modifier.size(26.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                        contentDescription = stringResource(
                            if (row.isExpanded) R.string.action_collapse else R.string.action_expand,
                        ),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier
                            .size(15.dp)
                            .rotate(arrowRotation),
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(26.dp))
            }

            Spacer(modifier = Modifier.width(4.dp))

            Icon(
                painter = rememberSymbolPainter(
                    if (entry.isEffectivelyHidden) MiuixIcons.Symbol.FolderFill else MiuixIcons.Symbol.Folder,
                ),
                contentDescription = null,
                tint = if (entry.isEffectivelyHidden) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
                modifier = Modifier.size(22.dp),
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.name,
                    style = MiuixTheme.textStyles.body1,
                    color = MiuixTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = entry.isEffectivelyHidden,
                onCheckedChange = onToggleNomedia,
            )
        }
    }
}

@Composable
private fun FlatFolderCard(
    entry: FolderEntry,
    onToggle: (Boolean) -> Unit,
) {
    val summaryParts = listOfNotNull(
        entry.relativePath,
        if (entry.directMediaCount > 0) {
            stringResource(R.string.folder_media_count, entry.directMediaCount)
        } else {
            null
        },
        if (entry.allChildrenHidden) stringResource(R.string.folder_subfolders_hidden) else null,
        if (entry.inheritedHidden) stringResource(R.string.folder_parent_hidden) else null,
    )

    Card(modifier = Modifier.fillMaxWidth()) {
        SwitchPreference(
            checked = entry.isEffectivelyHidden,
            onCheckedChange = onToggle,
            title = entry.name,
            summary = summaryParts.joinToString("  "),
            startAction = {
                Icon(
                    painter = rememberSymbolPainter(
                        if (entry.isEffectivelyHidden) MiuixIcons.Symbol.FolderFill else MiuixIcons.Symbol.Folder,
                    ),
                    contentDescription = null,
                    tint = if (entry.isEffectivelyHidden) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    },
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(24.dp),
                )
            },
        )
    }
}

@Composable
private fun LoadingBox() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        InfiniteProgressIndicator()
    }
}

@Composable
private fun EmptyBox() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.empty_no_matching_folders),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun PermissionPrompt(
    modifier: Modifier = Modifier,
    onRequestPermission: () -> Unit,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.permission_title),
                    style = MiuixTheme.textStyles.title3,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.permission_description),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    text = stringResource(R.string.permission_grant),
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
