package com.example.telegrambackupandroid.backup

internal enum class FileType(val mimePrefix: String? = null) {
    IMAGES("image/"),
    AUDIO("audio/"),
    VIDEO("video/"),
    EXTENSIONS
}

internal data class FileTypeRule(
    val id: String,
    val type: FileType,
    val extensions: List<String> = emptyList(),
    val destination: String? = null,
    val destinationId: String? = null
) {
    fun matches(fileName: String, mimeType: String?): Boolean {
        val prefix = type.mimePrefix
        return if (prefix != null) {
            mimeType?.startsWith(prefix, ignoreCase = true) == true
        } else {
            extensions.any { fileName.endsWith(".$it", ignoreCase = true) }
        }
    }
}

private val extensionSeparator = Regex("[,\\s]+")
private val extensionPattern = Regex("[a-z0-9][a-z0-9_+-]*(?:\\.[a-z0-9][a-z0-9_+-]*)*")

internal fun parseExtensions(input: String): List<String>? {
    val extensions = input.split(extensionSeparator)
        .filter(String::isNotEmpty)
        .map { it.removePrefix(".").lowercase() }
        .distinct()
    return extensions.takeIf { it.isNotEmpty() && it.all(extensionPattern::matches) }
}

// A null rule or destination means skip. When sends overlap, the first matching send wins.
internal fun resolveFileTypeRule(
    rules: List<FileTypeRule>,
    fileName: String,
    mimeType: String?
): FileTypeRule? {
    var firstSend: FileTypeRule? = null
    for (rule in rules) {
        if (!rule.matches(fileName, mimeType)) continue
        if (rule.destination == null) return rule
        if (firstSend == null) firstSend = rule
    }
    return firstSend
}
