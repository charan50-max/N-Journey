package com.firmwarejourney.app.data.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Manages local private copies of imported Markdown files so the application
 * never depends on persistent external SAF URIs or moved external files.
 *
 * Hardened against path traversal and unbounded memory reads (OOM).
 */
class MarkdownFileStorage(private val context: Context) {

    companion object {
        // 10 MB ceiling safely accommodates >10,000-node roadmaps while preventing OOM
        private const val MAX_FILE_BYTES = 10L * 1024L * 1024L
        private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
    }

    private val modulesDir: File
        get() = File(context.filesDir, "modules").apply {
            if (!exists()) mkdirs()
        }

    fun isSafeModuleId(moduleId: String): Boolean = SAFE_ID_REGEX.matches(moduleId)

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
        return stream.use { input ->
            val buffer = ByteArray(8192)
            val output = ByteArrayOutputStream()
            var totalBytes = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                totalBytes += read
                if (totalBytes > MAX_FILE_BYTES) {
                    throw IOException("Selected file exceeds the 10 MB safety limit.")
                }
                output.write(buffer, 0, read)
            }
            output.toString(Charsets.UTF_8.name())
        }
    }

    @Throws(IOException::class)
    fun writeTextToUri(uri: Uri, content: String) {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
            it.write(content)
        } ?: throw IOException("Unable to open destination file for writing.")
    }

    @Throws(IOException::class)
    fun savePrivateCopy(moduleId: String, markdownContent: String): String {
        if (!isSafeModuleId(moduleId)) {
            throw SecurityException("Invalid module identifier.")
        }
        val dir = modulesDir.canonicalFile
        val target = File(dir, "$moduleId.md").canonicalFile
        if (target.parentFile != dir) {
            throw SecurityException("Refused path traversal outside private modules directory.")
        }
        target.writeText(markdownContent, Charsets.UTF_8)
        return target.absolutePath
    }

    fun readPrivateCopy(path: String): String? {
        if (path.isBlank()) return null
        val dir = modulesDir.canonicalFile
        val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return null
        if (file.parentFile != dir || !file.exists() || !file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun deletePrivateCopy(path: String) {
        if (path.isBlank()) return
        val dir = modulesDir.canonicalFile
        val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return
        if (file.exists() && file.parentFile == dir) {
            file.delete()
        }
    }

    fun pruneOrphanedFiles(validModuleIds: Set<String>) {
        val dir = modulesDir.canonicalFile
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.extension.equals("md", ignoreCase = true)) {
                val id = file.nameWithoutExtension
                if (id !in validModuleIds) {
                    file.delete()
                }
            }
        }
    }
}
