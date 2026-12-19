package com.firmwarejourney.app.domain.parser

/**
 * Strictly enforces that only `.md` files (case-insensitive) are accepted as module input.
 * Rejects `.txt`, `.pdf`, `.doc`, `.docx`, `.csv`, `.json`, `.html`, `.xml`, `.markdown`, etc.
 */
object MarkdownFileValidator {

    fun isSupportedMarkdownFileName(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return false
        val trimmed = fileName.trim()
        val lastDot = trimmed.lastIndexOf('.')
        if (lastDot <= 0 || lastDot == trimmed.lastIndex) return false
        val ext = trimmed.substring(lastDot + 1)
        return ext.equals("md", ignoreCase = true)
    }

    fun validateFileName(fileName: String?): ParseValidationError? {
        if (fileName.isNullOrBlank()) {
            return ParseValidationError(
                lineNumber = null,
                message = "Could not determine file name. Only .md Markdown files are supported."
            )
        }
        if (!isSupportedMarkdownFileName(fileName)) {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val extDisplay = if (ext.isBlank() || ext == fileName.lowercase()) "no extension" else ".$ext"
            return ParseValidationError(
                lineNumber = null,
                message = "Unsupported file format ($extDisplay). Only .md files can be used to create or import a module."
            )
        }
        return null
    }
}
