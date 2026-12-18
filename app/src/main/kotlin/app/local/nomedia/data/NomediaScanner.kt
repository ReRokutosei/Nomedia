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
    val subdirCount: Int,
) {
    val hasSubdirs: Boolean get() = subdirCount > 0
}

data class TreeRow(
    val entry: FolderEntry,
    val depth: Int,
    val isExpanded: Boolean,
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

    suspend fun scanAllFolders(): List<FolderEntry> = withContext(Dispatchers.IO) {
        val root = storageRoot()
        val rootPath = root.absolutePath
        val result = ArrayList<FolderEntry>(128)

        fun walk(dir: File, ancestorHidden: Boolean, depth: Int) {
            if (depth > 8) return
            val rel = dir.absolutePath.removePrefix(rootPath).trimStart('/')
            if (rel in SKIP_RELATIVE_PATHS) return

            val children = dir.listFiles() ?: return
            var hasNomedia = false
            var directMediaCount = 0
            val subdirs = ArrayList<File>()

            for (child in children) {
                val childName = child.name
                if (child.isFile) {
                    if (childName == ".nomedia") {
                        hasNomedia = true
                    } else if (!childName.startsWith(".")) {
                        val ext = childName.substringAfterLast('.', "").lowercase()
                        if (ext in MEDIA_EXTENSIONS) {
                            directMediaCount++
                        }
                    }
                } else if (child.isDirectory && !childName.startsWith(".")) {
                    val subRel = child.absolutePath.removePrefix(rootPath).trimStart('/')
                    if (subRel !in SKIP_RELATIVE_PATHS) {
                        subdirs.add(child)
                    }
                }
            }

            if (rel.isNotEmpty() && (hasNomedia || directMediaCount > 0)) {
                result.add(
                    FolderEntry(
                        path = dir.absolutePath,
                        name = dir.name,
                        relativePath = rel,
                        hasNomedia = hasNomedia,
                        inheritedHidden = ancestorHidden && !hasNomedia,
                        directMediaCount = directMediaCount,
                        subdirCount = subdirs.size,
                    )
                )
            }

            val nextAncestorHidden = ancestorHidden || hasNomedia
            subdirs.sortBy { it.name.lowercase() }
            for (sub in subdirs) {
                walk(sub, nextAncestorHidden, depth + 1)
            }
        }

        walk(root, ancestorHidden = false, depth = 0)
        result.sortWith(compareBy<FolderEntry> { !it.hasNomedia }.thenBy { it.relativePath.lowercase() })
        result
    }

    suspend fun listChildren(dir: File): List<FolderEntry> = withContext(Dispatchers.IO) {
        val rootPath = storageRoot().absolutePath
        val ancestorHidden = isAncestorHidden(dir, rootPath)
        val children = dir.listFiles() ?: return@withContext emptyList()

        children
            .asSequence()
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .filter { sub ->
                val rel = sub.absolutePath.removePrefix(rootPath).trimStart('/')
                rel !in SKIP_RELATIVE_PATHS
            }
            .sortedBy { it.name.lowercase() }
            .map { sub ->
                val rel = sub.absolutePath.removePrefix(rootPath).trimStart('/')
                val subChildren = sub.listFiles().orEmpty()
                var hasNomedia = false
                var mediaCount = 0
                var subCount = 0
                for (f in subChildren) {
                    val name = f.name
                    if (f.isFile) {
                        if (name == ".nomedia") {
                            hasNomedia = true
                        } else if (!name.startsWith(".")) {
                            val ext = name.substringAfterLast('.', "").lowercase()
                            if (ext in MEDIA_EXTENSIONS) mediaCount++
                        }
                    } else if (f.isDirectory && !name.startsWith(".")) {
                        val childRel = f.absolutePath.removePrefix(rootPath).trimStart('/')
                        if (childRel !in SKIP_RELATIVE_PATHS) subCount++
                    }
                }
                FolderEntry(
                    path = sub.absolutePath,
                    name = sub.name,
                    relativePath = rel,
                    hasNomedia = hasNomedia,
                    inheritedHidden = ancestorHidden && !hasNomedia,
                    directMediaCount = mediaCount,
                    subdirCount = subCount,
                )
            }
            .toList()
    }

    fun isAncestorHidden(dir: File, rootPath: String): Boolean {
        var cur: File? = dir
        while (cur != null && cur.absolutePath.length >= rootPath.length) {
            if (File(cur, ".nomedia").exists()) return true
            if (cur.absolutePath == rootPath) break
            cur = cur.parentFile
        }
        return false
    }

    suspend fun setNomedia(context: Context, folderPath: String, enable: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(folderPath)
                require(dir.exists() && dir.isDirectory) { "目录不存在: $folderPath" }
                val nomediaFile = File(dir, ".nomedia")
                if (enable) {
                    if (!nomediaFile.exists()) {
                        check(nomediaFile.createNewFile()) { "无法创建 .nomedia" }
                    }
                } else {
                    if (nomediaFile.exists()) {
                        check(nomediaFile.delete()) { "无法删除 .nomedia" }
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
