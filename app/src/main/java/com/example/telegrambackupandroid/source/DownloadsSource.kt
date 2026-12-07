package com.example.telegrambackupandroid.source

import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import com.example.telegrambackupandroid.backup.buildBackupPreview
import com.example.telegrambackupandroid.backup.PreviewDocument
import com.example.telegrambackupandroid.backup.PreviewOptions
import com.example.telegrambackupandroid.backup.PreviewRow
import java.io.File
import java.io.IOException
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.Files
import java.nio.file.LinkOption
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class DownloadsSource {
    @Suppress("DEPRECATION")
    private val publicDirectory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    val folderUri: Uri get() = Uri.fromFile(publicDirectory)

    fun hasPermission(): Boolean = Environment.isExternalStorageManager()

    fun isAccessible(): Boolean = rootDirectory() != null

    suspend fun readBaseline(): Set<String>? {
        val root = rootDirectory() ?: return null
        val scope = currentCoroutineContext()
        return snapshotExistingDownloads { parent ->
            readChildren(root, parent) { scope.ensureActive() }
        }
    }

    suspend fun scan(folder: BackupFolder, options: PreviewOptions): List<PreviewRow>? {
        val root = rootDirectory() ?: return null
        val scope = currentCoroutineContext()
        return buildBackupPreview("", folder.rules, options, folder.downloads) { parent ->
            readChildren(root, parent) { scope.ensureActive() }
        }
    }

    fun resolveFile(relativePath: String): Pair<Uri, PreviewDocument>? {
        val root = rootDirectory() ?: return null
        val file = scopedDownloadPath(root, relativePath) ?: return null
        val document = readMetadata(file, relativePath)?.takeUnless { it.isFolder } ?: return null
        return Uri.fromFile(file) to document
    }

    private fun rootDirectory(): File? {
        if (!hasPermission()) return null
        return try {
            val parent = publicDirectory.parentFile?.canonicalFile ?: return null
            val directory = File(parent, publicDirectory.name)
            directory.takeIf {
                !Files.isSymbolicLink(it.toPath()) && it.isDirectory && it.canRead() &&
                    Environment.isExternalStorageManager(it)
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun readChildren(root: File, parent: String, checkActive: () -> Unit): List<PreviewDocument>? {
        checkActive()
        if (!hasPermission()) return null
        val directory = scopedDownloadPath(root, parent) ?: return null
        return try {
            val children = directory.listFiles() ?: return null
            buildList {
                for (child in children) {
                    checkActive()
                    if (Files.isSymbolicLink(child.toPath())) continue
                    val relative = if (parent.isEmpty()) child.name else "$parent/${child.name}"
                    val path = scopedDownloadPath(root, relative) ?: return null
                    val document = readMetadata(path, relative) ?: return null
                    add(document)
                }
            }
        } catch (_: SecurityException) {
            null
        }
    }

    private fun readMetadata(file: File, relativePath: String): PreviewDocument? = try {
        val attributes = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        if (!attributes.isRegularFile && !attributes.isDirectory) null
        else PreviewDocument(
            id = relativePath,
            name = file.name,
            mimeType = if (attributes.isDirectory) null
                else MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()),
            isFolder = attributes.isDirectory,
            size = attributes.size().takeUnless { attributes.isDirectory },
            fileKey = attributes.fileKey()?.toString()
        )
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}
