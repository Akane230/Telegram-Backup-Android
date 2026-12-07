package com.example.telegrambackupandroid.source

import com.example.telegrambackupandroid.backup.PreviewDocument
import java.io.File
import java.io.IOException

internal enum class DownloadsMode {
    NEW_ONLY,
    INCLUDE_EXISTING
}

internal data class DownloadsConfiguration(
    val mode: DownloadsMode,
    val baseline: Set<String>,
    val revision: String
) {
    fun wasPresent(document: PreviewDocument): Boolean =
        mode == DownloadsMode.NEW_ONLY &&
            ("path:${document.id}" in baseline || document.fileKey?.let { "file:$it" in baseline } == true)
}

// A missing directory listing makes the snapshot incomplete. Never enroll a partial baseline.
internal fun snapshotExistingDownloads(readChildren: (String) -> List<PreviewDocument>?): Set<String>? {
    val existing = mutableSetOf<String>()
    val directories = ArrayDeque<String>()
    directories.add("")
    while (directories.isNotEmpty()) {
        val children = readChildren(directories.removeFirst()) ?: return null
        for (document in children) {
            if (document.isFolder) {
                directories.add(document.id)
            } else {
                existing.add("path:${document.id}")
                document.fileKey?.let { existing.add("file:$it") }
            }
        }
    }
    return existing
}

internal fun scopedDownloadPath(root: File, relativePath: String): File? {
    if (relativePath.isEmpty()) return root
    if (relativePath.split('/').any { it.isEmpty() || it == "." || it == ".." || '\u0000' in it }) return null

    return try {
        val rootPath = root.canonicalFile.toPath()
        val child = rootPath.resolve(relativePath)
        val canonical = child.toFile().canonicalFile.toPath()
        canonical.toFile().takeIf { child == canonical && canonical != rootPath && canonical.startsWith(rootPath) }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: SecurityException) {
        null
    }
}
