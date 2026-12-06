package com.example.codeeditor.terminal

import android.net.Uri
import android.provider.DocumentsContract

private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
private const val TERMUX_AUTHORITY = "com.termux.documents"

/**
    The filesystem path behind a folder picked with the system file picker, or null if it has none
    (e.g. a cloud provider). Termux can open a shared-storage path only after `termux-setup-storage`.
 */
fun filesystemPathOf(treeUri: Uri?): String? {
    if (treeUri == null) return null
    val documentId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return null
    return filesystemPath(treeUri.authority, documentId)
}

/** The path behind a document of a local storage provider, or null for any other provider. */
fun filesystemPath(authority: String?, documentId: String): String? = when (authority) {
    EXTERNAL_STORAGE_AUTHORITY -> externalStoragePath(documentId)
    TERMUX_AUTHORITY -> termuxPath(documentId)
    else -> null
}

/** `primary:Documents/proj` → `/storage/emulated/0/Documents/proj`; `1A2B-3C4D:x` → `/storage/1A2B-3C4D/x`. */
private fun externalStoragePath(documentId: String): String? {
    val volume = documentId.substringBefore(':', missingDelimiterValue = "")
    if (volume.isEmpty()) return null
    val root = if (volume == "primary") "/storage/emulated/0" else "/storage/$volume"
    val relative = documentId.substringAfter(':').trim('/')
    return if (relative.isEmpty()) root else "$root/$relative"
}

/** Termux's provider uses the absolute path as the document ID. */
private fun termuxPath(documentId: String): String? {
    if (!documentId.startsWith("/")) return null
    return documentId.trimEnd('/').ifEmpty { "/" }
}
