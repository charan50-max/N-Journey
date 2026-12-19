package com.firmwarejourney.app.domain.parser

/**
 * Deterministic ID generator for modules, days, and tasks.
 */
object ModuleIdGenerator {

    fun dayId(moduleId: String, dayNumber: Int): String {
        val padded = dayNumber.toString().padStart(3, '0')
        return "${moduleId}_day_$padded"
    }

    fun taskId(moduleId: String, dayNumber: Int, sortOrder: Int): String {
        val day = dayId(moduleId, dayNumber)
        val paddedTask = sortOrder.toString().padStart(3, '0')
        return "${day}_task_$paddedTask"
    }
}

data class ParsedTask(
    val sortOrder: Int,
    val title: String,
    val description: String? = null,
    val estimatedMinutes: Int? = null,
    val lineNumber: Int
)

data class ParsedDay(
    val dayNumber: Int,
    val title: String,
    val topic: String? = null,
    val estimatedMinutes: Int? = null,
    val tasks: List<ParsedTask>,
    val lineNumber: Int
)

data class ParsedModule(
    val title: String,
    val description: String,
    val declaredTotalDays: Int?,
    val days: List<ParsedDay>
) {
    val totalDays: Int get() = days.size
    val totalTasks: Int get() = days.sumOf { it.tasks.size }
    val maxTasksPerDay: Int get() = days.maxOfOrNull { it.tasks.size } ?: 0
}

data class ImportPreview(
    val moduleTitle: String,
    val description: String,
    val totalDays: Int,
    val totalTasks: Int,
    val maxTasksPerDay: Int,
    val firstDayTitle: String,
    val lastDayTitle: String,
    val sourceFileName: String
)

data class ParseValidationError(
    val lineNumber: Int?,
    val message: String
) {
    fun format(): String = if (lineNumber != null) "Line $lineNumber: $message" else message
}

sealed interface ParseResult {
    data class Success(
        val module: ParsedModule,
        val preview: ImportPreview,
        val rawMarkdown: String
    ) : ParseResult

    data class Failure(
        val errors: List<ParseValidationError>
    ) : ParseResult {
        val primaryMessage: String
            get() = errors.firstOrNull()?.format() ?: "Invalid Markdown module file."
    }
}
