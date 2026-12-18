package app.local.nomedia.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class FolderEntry(
    val path: String,
    val name: String,
    val relativePath: String,
    val hasNomedia: Boolean,
    val inheritedHidden: Boolean,
    val directMediaCount: Int,
    val totalMediaCount: Int,
    val visibleSubdirCount: Int,
) {
    val hasSubdirs: Boolean get() = visibleSubdirCount > 0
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

    private val MEDIA_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "avif", "dng",
        "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v", "ts",
        "mp3", "flac", "wav", "ogg", "m4a", "aac", "opus",
    )

    private val SKIP_RELATIVE_PATHS = setOf(
        "Android/data",
        "Android/obb",
    )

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

            val entry = FolderEntry(
                path = dir.absolutePath,
                name = dir.name,
                relativePath = rel,
                hasNomedia = hasNomedia,
                inheritedHidden = ancestorHidden && !hasNomedia,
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
                require(dir.exists() && dir.isDirectory) { "目录不存在" }
                val nomediaFile = File(dir, ".nomedia")
                if (enable) {
                    if (!nomediaFile.exists()) {
                        check(nomediaFile.createNewFile()) { "创建失败" }
                    }
                } else {
                    if (nomediaFile.exists()) {
                        check(nomediaFile.delete()) { "删除失败" }
                    }
                }
                triggerMediaScan(context, dir)
            }
        }

    private fun triggerMediaScan(context: Context, dir: File) {
        val paths = ArrayList<String>()
        paths.add(dir.absolutePath)
        dir.listFiles()?.forEach { child ->
            if (child.isFile) {
                val ext = child.name.substringAfterLast('.', "").lowercase()
                if (child.name == ".nomedia" || ext in MEDIA_EXTENSIONS) {
                    paths.add(child.absolutePath)
                }
            }
        }
        if (paths.isNotEmpty()) {
            MediaScannerConnection.scanFile(
                context.applicationContext,
                paths.toTypedArray(),
                null,
                null,
            )
        }
    }
}
