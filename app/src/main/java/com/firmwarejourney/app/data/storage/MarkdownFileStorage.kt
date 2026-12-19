package com.firmwarejourney.app.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException

/**
 * Manages local private copies of imported Markdown files so the application
 * never depends on persistent external SAF URIs or moved external files.
 */
class MarkdownFileStorage(private val context: Context) {

    private val modulesDir: File
        get() = File(context.filesDir, "modules").apply {
            if (!exists()) mkdirs()
        }

    fun resolveDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    @Throws(IOException::class)
    fun readTextFromUri(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open selected file.")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Throws(IOException::class)
    fun savePrivateCopy(moduleId: String, markdownContent: String): String {
        val target = File(modulesDir, "$moduleId.md")
        target.writeText(markdownContent, Charsets.UTF_8)
        return target.absolutePath
    }

    fun readPrivateCopy(path: String): String? {
        val file = File(path)
        return if (file.exists() && file.isFile) {
            runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        } else {
            null
        }
    }

    fun deletePrivateCopy(path: String) {
        val file = File(path)
        if (file.exists() && file.parentFile?.canonicalPath == modulesDir.canonicalPath) {
            file.delete()
        }
    }
}
