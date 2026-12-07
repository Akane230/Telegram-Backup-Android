package com.example.telegrambackupandroid.backup

import com.example.telegrambackupandroid.source.DownloadsConfiguration

internal data class PreviewOptions(
    val includeSubfolders: Boolean,
    val excludedPaths: Set<String>
)

internal data class PreviewDocument(
    val id: String,
    val name: String,
    val mimeType: String?,
    val isFolder: Boolean = false,
    val size: Long? = null,
    val fileKey: String? = null
)

internal data class PreviewRow(
    val path: String,
    val outcome: PreviewOutcome,
    val uploadDocument: PreviewDocument? = null
)

internal sealed interface PreviewOutcome {
    data class MatchedRule(val rule: FileTypeRule) : PreviewOutcome
    data object NoMatchingRule : PreviewOutcome
    data object ExcludedFile : PreviewOutcome
    data object ExcludedFolder : PreviewOutcome
    data object ExistingAtSetup : PreviewOutcome
    data object UnreadableFolder : PreviewOutcome
}

internal fun parsePreviewExclusions(input: String): Set<String>? {
    val paths = input.lineSequence().map(String::trim).filter(String::isNotEmpty).toList()
    if (paths.any { path ->
            path.trimEnd('/').split('/').any { it.isEmpty() || it == "." || it == ".." }
        }
    ) return null
    return paths.map { it.trimEnd('/') }.toSet()
}

private class PendingFolder(val id: String, val path: String, val parent: PendingFolder? = null)

// Null indicates that the selected root could not be read.
internal fun buildBackupPreview(
    rootId: String,
    rules: List<FileTypeRule>,
    options: PreviewOptions,
    downloads: DownloadsConfiguration? = null,
    readChildren: (String) -> List<PreviewDocument>?
): List<PreviewRow>? {
    val pending = ArrayDeque<PendingFolder>()
    val rows = mutableListOf<PreviewRow>()
    pending.add(PendingFolder(rootId, ""))

    while (pending.isNotEmpty()) {
        val folder = pending.removeFirst()
        val children = readChildren(folder.id)
        if (children == null) {
            if (folder.path.isEmpty()) return null
            rows.add(PreviewRow(folder.path, PreviewOutcome.UnreadableFolder))
            continue
        }

        for (document in children) {
            val path = if (folder.path.isEmpty()) document.name else "${folder.path}/${document.name}"
            if (document.isFolder) {
                if (!options.includeSubfolders) continue
                if (path in options.excludedPaths) {
                    rows.add(PreviewRow(path, PreviewOutcome.ExcludedFolder))
                } else if (generateSequence(folder) { it.parent }.any { it.id == document.id }) {
                    rows.add(PreviewRow(path, PreviewOutcome.UnreadableFolder))
                } else {
                    pending.add(PendingFolder(document.id, path, folder))
                }
                continue
            }

            val outcome = if (path in options.excludedPaths) {
                PreviewOutcome.ExcludedFile
            } else if (downloads?.wasPresent(document) == true) {
                PreviewOutcome.ExistingAtSetup
            } else {
                val rule = resolveFileTypeRule(rules, document.name, document.mimeType)
                if (rule == null) PreviewOutcome.NoMatchingRule else PreviewOutcome.MatchedRule(rule)
            }
            val uploadDocument = document.takeIf {
                outcome is PreviewOutcome.MatchedRule && outcome.rule.destination != null
            }
            rows.add(PreviewRow(path, outcome, uploadDocument))
        }
    }
    return rows.sortedWith(compareBy({ it.path.lowercase() }, { it.path }))
}
