package app.local.nomedia.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import androidx.annotation.StringRes
import app.local.nomedia.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

class NomediaException(
    @StringRes val messageRes: Int,
    val formatArgs: List<Any> = emptyList(),
    fallbackMessage: String,
) : IllegalStateException(fallbackMessage)

data class FolderEntry(
    val path: String,
    val name: String,
    val relativePath: String,
    val hasNomedia: Boolean,
    val inheritedHidden: Boolean,
    val allChildrenHidden: Boolean = false,
    val directMediaCount: Int,
    val totalMediaCount: Int,
    val visibleSubdirCount: Int,
) {
    val hasSubdirs: Boolean get() = visibleSubdirCount > 0
    val isEffectivelyHidden: Boolean get() = hasNomedia || allChildrenHidden
}

data class TreeRow(
    val entry: FolderEntry,
    val depth: Int,
    val isExpanded: Boolean,
)

data class ScanSnapshot(
    val flatFolders: List<FolderEntry>,
    val treeChildren: Map<String, List<FolderEntry>>,
)

object NomediaScanner {

    private const val MEDIA_SCAN_BATCH_SIZE = 250

    private val MEDIA_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "avif", "dng",
        "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v", "ts",
        "mp3", "flac", "wav", "ogg", "m4a", "aac", "opus",
    )

    private val SKIP_RELATIVE_PATHS = setOf(
        "Android/data",
        "Android/obb",
    )

    // Android MediaProvider manages these top-level public collections specially:
    // placing .nomedia directly in them can be hidden from readdir() or removed by the OS.
    private val PROTECTED_TOP_LEVEL_DIRS = setOf(
        "Music",
        "Pictures",
        "Movies",
        "DCIM",
        "Download",
        "Documents",
        "Podcasts",
        "Alarms",
        "Notifications",
        "Ringtones",
        "Audiobooks",
        "Recordings",
    )

    fun isProtectedRootDir(relativePath: String): Boolean = relativePath in PROTECTED_TOP_LEVEL_DIRS

    fun storageRoot(): File = Environment.getExternalStorageDirectory()

    /**
     * Scans external storage and returns:
     * - flatFolders: all directories with direct media or a .nomedia file
     * - treeChildren: pruned tree containing only branches with media or .nomedia
     */
    suspend fun scanMediaTree(): ScanSnapshot = withContext(Dispatchers.IO) {
        val root = storageRoot()
        val rootPath = root.absolutePath
        val flat = ArrayList<FolderEntry>(128)
        val treeChildren = LinkedHashMap<String, List<FolderEntry>>()

        fun walk(dir: File, ancestorHidden: Boolean, depth: Int): FolderEntry? {
            if (depth > 8) return null
            val rel = dir.absolutePath.removePrefix(rootPath).trimStart('/')
            if (rel in SKIP_RELATIVE_PATHS) return null

            val files = dir.listFiles() ?: return null
            var hasNomedia = false
            var directMedia = 0
            val subdirs = ArrayList<File>()

            for (child in files) {
                if (Files.isSymbolicLink(child.toPath())) continue
                val name = child.name
                if (child.isFile) {
                    if (name == ".nomedia") {
                        hasNomedia = true
                    } else if (!name.startsWith(".")) {
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext in MEDIA_EXTENSIONS) directMedia++
                    }
                } else if (child.isDirectory && !name.startsWith(".")) {
                    val subRel = child.absolutePath.removePrefix(rootPath).trimStart('/')
                    if (subRel !in SKIP_RELATIVE_PATHS) subdirs.add(child)
                }
            }

            if (!hasNomedia && File(dir, ".nomedia").isFile) {
                hasNomedia = true
            }

            subdirs.sortBy { it.name.lowercase() }
            val nextAncestorHidden = ancestorHidden || hasNomedia
            val keptChildren = ArrayList<FolderEntry>()
            var totalMedia = directMedia

            for (sub in subdirs) {
                val childEntry = walk(sub, nextAncestorHidden, depth + 1)
                if (childEntry != null) {
                    keptChildren.add(childEntry)
                    totalMedia += childEntry.totalMediaCount
                }
            }

            val relevant = hasNomedia || directMedia > 0 || keptChildren.isNotEmpty()
            if (!relevant && rel.isNotEmpty()) return null

            if (keptChildren.isNotEmpty()) {
                treeChildren[dir.absolutePath] = keptChildren
            }

            if (rel.isEmpty()) return null

            val isProtectedRoot = isProtectedRootDir(rel)
            val allChildrenHidden = !hasNomedia &&
                (isProtectedRoot || directMedia == 0) &&
                keptChildren.isNotEmpty() &&
                keptChildren.all { it.isEffectivelyHidden }

            val entry = FolderEntry(
                path = dir.absolutePath,
                name = dir.name,
                relativePath = rel,
                hasNomedia = hasNomedia,
                inheritedHidden = ancestorHidden && !hasNomedia,
                allChildrenHidden = allChildrenHidden,
                directMediaCount = directMedia,
                totalMediaCount = totalMedia,
                visibleSubdirCount = keptChildren.size,
            )

            if (hasNomedia || directMedia > 0) {
                flat.add(entry)
            }
            return entry
        }

        walk(root, ancestorHidden = false, depth = 0)
        flat.sortWith(compareBy<FolderEntry> { !it.hasNomedia }.thenBy { it.relativePath.lowercase() })
        ScanSnapshot(flatFolders = flat, treeChildren = treeChildren)
    }

    suspend fun setNomedia(context: Context, folderPath: String, enable: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(folderPath)
                if (!dir.exists() || !dir.isDirectory) {
                    throw NomediaException(
                        messageRes = R.string.error_folder_not_found,
                        fallbackMessage = "Folder not found",
                    )
                }
                val nomediaFile = File(dir, ".nomedia")
                if (enable) {
                    if (!nomediaFile.exists() && !nomediaFile.createNewFile()) {
                        throw NomediaException(
                            messageRes = R.string.error_create_failed,
                            fallbackMessage = "Failed to create .nomedia",
                        )
                    }
                } else {
                    Files.deleteIfExists(nomediaFile.toPath())
                }
                triggerMediaScan(context, dir)
            }
        }

    /**
     * Hides all media-bearing subdirectories under [folderPath] without creating
     * a .nomedia file inside [folderPath] itself (used for Android protected root dirs).
     */
    suspend fun setNomediaOnSubdirs(context: Context, folderPath: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rootPath = storageRoot().absolutePath
                val startDir = File(folderPath)
                if (!startDir.exists() || !startDir.isDirectory) {
                    throw NomediaException(
                        messageRes = R.string.error_folder_not_found,
                        fallbackMessage = "Folder not found",
                    )
                }

                val touchedDirs = ArrayList<File>()
                var createdCount = 0

                val staleRootNomedia = File(startDir, ".nomedia")
                if (staleRootNomedia.isFile) {
                    val deleted = runCatching { Files.deleteIfExists(staleRootNomedia.toPath()) }.getOrDefault(false)
                    if (deleted) {
                        touchedDirs.add(startDir)
                    }
                }

                fun hideWalk(dir: File, depth: Int): Boolean {
                    if (depth > 8) return false
                    val rel = dir.absolutePath.removePrefix(rootPath).trimStart('/')
                    if (rel in SKIP_RELATIVE_PATHS) return false
                    val files = dir.listFiles() ?: return false

                    var hasDirectMedia = false
                    val subdirs = ArrayList<File>()
                    for (child in files) {
                        if (Files.isSymbolicLink(child.toPath())) continue
                        val name = child.name
                        if (child.isFile && !name.startsWith(".")) {
                            val ext = name.substringAfterLast('.', "").lowercase()
                            if (ext in MEDIA_EXTENSIONS) hasDirectMedia = true
                        } else if (child.isDirectory && !name.startsWith(".")) {
                            val subRel = child.absolutePath.removePrefix(rootPath).trimStart('/')
                            if (subRel !in SKIP_RELATIVE_PATHS) subdirs.add(child)
                        }
                    }

                    var hasSubMedia = false
                    if (dir != startDir) {
                        val nomediaFile = File(dir, ".nomedia")
                        if (!nomediaFile.isFile) {
                            if (hasDirectMedia) {
                                if (!nomediaFile.createNewFile()) {
                                    throw NomediaException(
                                        messageRes = R.string.error_create_failed_folder,
                                        formatArgs = listOf(dir.name),
                                        fallbackMessage = "Failed to create .nomedia in ${dir.name}",
                                    )
                                }
                                createdCount++
                                touchedDirs.add(dir)
                                hasSubMedia = true
                            } else {
                                for (sub in subdirs) {
                                    if (hideWalk(sub, depth + 1)) hasSubMedia = true
                                }
                                if (hasSubMedia && !nomediaFile.isFile) {
                                    if (!nomediaFile.createNewFile()) {
                                        throw NomediaException(
                                            messageRes = R.string.error_create_failed_folder,
                                            formatArgs = listOf(dir.name),
                                            fallbackMessage = "Failed to create .nomedia in ${dir.name}",
                                        )
                                    }
                                    createdCount++
                                    touchedDirs.add(dir)
                                }
                            }
                        } else {
                            hasSubMedia = true
                        }
                        return hasDirectMedia || hasSubMedia
                    } else {
                        for (sub in subdirs) {
                            if (hideWalk(sub, depth + 1)) hasSubMedia = true
                        }
                        return hasSubMedia
                    }
                }

                hideWalk(startDir, depth = 0)
                if (touchedDirs.isNotEmpty()) {
                    triggerMediaScan(context, touchedDirs)
                }
                createdCount
            }
        }

    suspend fun clearNomediaRecursive(context: Context, folderPath: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = storageRoot()
                val rootPath = root.absolutePath
                val startDir = File(folderPath)
                if (!startDir.exists() || !startDir.isDirectory) {
                    throw NomediaException(
                        messageRes = R.string.error_folder_not_found,
                        fallbackMessage = "Folder not found",
                    )
                }

                val touchedDirs = ArrayList<File>()
                var removedCount = 0

                fun clearWalk(dir: File, depth: Int) {
                    if (depth > 8) return
                    val rel = dir.absolutePath.removePrefix(rootPath).trimStart('/')
                    if (rel in SKIP_RELATIVE_PATHS) return
                    val files = dir.listFiles() ?: return
                    val directNomedia = File(dir, ".nomedia")
                    if (directNomedia.isFile && Files.deleteIfExists(directNomedia.toPath())) {
                        removedCount++
                        touchedDirs.add(dir)
                    }
                    for (child in files) {
                        if (Files.isSymbolicLink(child.toPath())) continue
                        val name = child.name
                        if (child.isDirectory && !name.startsWith(".")) {
                            val subRel = child.absolutePath.removePrefix(rootPath).trimStart('/')
                            if (subRel !in SKIP_RELATIVE_PATHS) {
                                clearWalk(child, depth + 1)
                            }
                        }
                    }
                }

                clearWalk(startDir, depth = 0)
                if (touchedDirs.isNotEmpty()) {
                    triggerMediaScan(context, touchedDirs)
                }
                removedCount
            }
        }

    private fun triggerMediaScan(context: Context, dir: File) {
        triggerMediaScan(context, listOf(dir))
    }

    private fun triggerMediaScan(context: Context, dirs: List<File>) {
        val paths = ArrayList<String>()
        for (dir in dirs) {
            paths.add(dir.absolutePath)
            val nomediaPath = File(dir, ".nomedia")
            if (nomediaPath.isFile) {
                paths.add(nomediaPath.absolutePath)
            }
            dir.listFiles()?.forEach { child ->
                if (child.isFile && child.name != ".nomedia") {
                    val ext = child.name.substringAfterLast('.', "").lowercase()
                    if (ext in MEDIA_EXTENSIONS) {
                        paths.add(child.absolutePath)
                    }
                }
            }
        }
        if (paths.isNotEmpty()) {
            val appContext = context.applicationContext
            for (batch in paths.chunked(MEDIA_SCAN_BATCH_SIZE)) {
                MediaScannerConnection.scanFile(
                    appContext,
                    batch.toTypedArray(),
                    null,
                    null,
                )
            }
        }
    }
}
