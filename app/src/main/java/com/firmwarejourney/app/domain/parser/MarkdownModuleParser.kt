package com.firmwarejourney.app.domain.parser

/**
 * Deterministic, 100% offline parser and validator for Firmware Journey Markdown module files.
 *
 * Supported format:
 * ```markdown
 * # Module: Embedded Firmware & IoT Engineering
 *
 * > Description: A 365-day roadmap...
 * > Total Days: 365
 *
 * ## Day 1 — Introduction to C Programming
 *
 * - [ ] Understand variables and basic data types — 25 min
 *   Optional indented task detail
 * - [ ] Study operators and expressions — 25 min
 * ```
 */
class MarkdownModuleParser {

    companion object {
        const val MAX_TASKS_PER_DAY = 4
        const val MIN_TASKS_PER_DAY = 1
        private const val MAX_DURATION_MINUTES = 1440

        private val MODULE_HEADING_REGEX = Regex("""^#\s+(?:Module\s*:\s*)?(.+)$""", RegexOption.IGNORE_CASE)
        private val DESCRIPTION_META_REGEX = Regex("""^>\s*Description\s*:\s*(.*)$""", RegexOption.IGNORE_CASE)
        private val TOTAL_DAYS_META_REGEX = Regex("""^>\s*Total\s+(?:Nodes|Days)\s*:\s*(.*)$""", RegexOption.IGNORE_CASE)
        private val CONTINUATION_QUOTE_REGEX = Regex("""^>\s*(.+)$""")

        // Matches "## Node <number> [separator] <title>" or legacy "## Day <number> [separator] <title>"
        private val DAY_HEADING_PREFIX_REGEX = Regex("""^##\s+(?:Node|Day)\b(.*)$""", RegexOption.IGNORE_CASE)
        private val DAY_HEADING_FULL_REGEX = Regex(
            """^##\s+(?:Node|Day)\s+(\d+)\s*(?:[—–:\-|]\s*)(.+)$""",
            RegexOption.IGNORE_CASE
        )

        // Top-level checkbox tasks (0 or 1 leading space)
        private val UNCHECKED_TASK_REGEX = Regex("""^ ?-\s+\[ \]\s*(.*)$""")
        private val CHECKED_TASK_REGEX = Regex("""^ ?-\s+\[[xX]\]\s*(.*)$""")
        private val MALFORMED_CHECKBOX_REGEX = Regex("""^ ?[-*+]\s+\[[^\]]*\]\s*(.*)$""")
        private val UNSUPPORTED_TOP_BULLET_REGEX = Regex("""^ ?[-*+]\s+(.+)$""")

        // Optional duration suffix at end of task title, e.g. "— 25 min", "- 40 mins", "(30 min)"
        private val DURATION_SUFFIX_REGEX = Regex(
            """^(.*?)(?:\s*(?:[—–\-|]\s*|\()\s*(-?\d+)\s*(?:min|mins|minute|minutes)\s*\)?)\s*$""",
            RegexOption.IGNORE_CASE
        )
        private val INVALID_DURATION_SUFFIX_REGEX = Regex(
            """^(.*?)\s*[—–\-|]\s*([^\s]+)\s*(?:min|mins|minute|minutes)\s*$""",
            RegexOption.IGNORE_CASE
        )
    }

    fun parse(rawContent: String, sourceFileName: String): ParseResult {
        val fileError = MarkdownFileValidator.validateFileName(sourceFileName)
        if (fileError != null) {
            return ParseResult.Failure(listOf(fileError))
        }

        val cleaned = rawContent.removePrefix("\uFEFF")
        if (cleaned.isBlank()) {
            return ParseResult.Failure(
                listOf(ParseValidationError(null, "The Markdown file is empty."))
            )
        }

        val normalized = cleaned.replace("\r\n", "\n").replace("\r", "\n")
        val lines = normalized.split("\n")

        val errors = mutableListOf<ParseValidationError>()

        var moduleTitle: String? = null
        val descriptionParts = mutableListOf<String>()
        var readingDescription = false
        var declaredTotalDays: Int? = null

        val days = mutableListOf<MutableDayBuilder>()
        var currentDay: MutableDayBuilder? = null

        for ((index, rawLine) in lines.withIndex()) {
            val lineNumber = index + 1
            val trimmed = rawLine.trim()

            if (trimmed.isEmpty()) {
                readingDescription = false
                continue
            }

            // Top-level H1 heading -> Module title
            if (trimmed.startsWith("# ") || trimmed == "#") {
                readingDescription = false
                if (moduleTitle == null) {
                    val match = MODULE_HEADING_REGEX.matchEntire(trimmed)
                    val titleCandidate = match?.groupValues?.get(1)?.trim().orEmpty()
                    if (titleCandidate.isBlank()) {
                        errors += ParseValidationError(lineNumber, "Module title cannot be empty.")
                    } else {
                        moduleTitle = titleCandidate
                    }
                }
                continue
            }

            // Metadata blockquotes before first day
            if (currentDay == null && trimmed.startsWith(">")) {
                val descMatch = DESCRIPTION_META_REGEX.matchEntire(trimmed)
                val totalDaysMatch = TOTAL_DAYS_META_REGEX.matchEntire(trimmed)
                when {
                    descMatch != null -> {
                        val text = descMatch.groupValues[1].trim()
                        if (text.isNotEmpty()) descriptionParts += text
                        readingDescription = true
                    }
                    totalDaysMatch != null -> {
                        readingDescription = false
                        val rawNum = totalDaysMatch.groupValues[1].trim()
                        val parsed = rawNum.toIntOrNull()
                        if (parsed == null || parsed <= 0) {
                            errors += ParseValidationError(
                                lineNumber,
                                "Invalid Total Days value '$rawNum'. Expected a positive integer."
                            )
                        } else {
                            declaredTotalDays = parsed
                        }
                    }
                    readingDescription -> {
                        val cont = CONTINUATION_QUOTE_REGEX.matchEntire(trimmed)?.groupValues?.get(1)?.trim()
                        if (!cont.isNullOrEmpty()) descriptionParts += cont
                    }
                }
                continue
            }

            // Day heading (## Day ...)
            if (trimmed.startsWith("##")) {
                readingDescription = false
                if (DAY_HEADING_PREFIX_REGEX.matches(trimmed)) {
                    val fullMatch = DAY_HEADING_FULL_REGEX.matchEntire(trimmed)
                    if (fullMatch == null) {
                        errors += ParseValidationError(
                            lineNumber,
                            "Malformed day heading '$trimmed'. Expected format: '## Day 1 — Topic Title'."
                        )
                        currentDay = null
                    } else {
                        val dayNum = fullMatch.groupValues[1].toIntOrNull()
                        val dayTitle = fullMatch.groupValues[2].trim()
                        if (dayNum == null || dayNum <= 0) {
                            errors += ParseValidationError(
                                lineNumber,
                                "Invalid day number in heading '$trimmed'. Day numbers must start at 1."
                            )
                            currentDay = null
                        } else if (dayTitle.isBlank()) {
                            errors += ParseValidationError(
                                lineNumber,
                                "Day $dayNum is missing a title."
                            )
                            currentDay = null
                        } else {
                            val builder = MutableDayBuilder(
                                dayNumber = dayNum,
                                title = dayTitle,
                                lineNumber = lineNumber
                            )
                            days += builder
                            currentDay = builder
                        }
                    }
                }
                continue
            }

            // Inside a day section: parse tasks or indented task details
            val activeDay = currentDay
            if (activeDay != null) {
                val leadingSpaces = rawLine.takeWhile { it == ' ' || it == '\t' }
                val isIndentedDetail = leadingSpaces.length >= 2 || leadingSpaces.contains('\t')

                if (isIndentedDetail) {
                    // Indented content attaches as optional detail to the most recent task,
                    // and does NOT count toward the day's task total.
                    val lastTask = activeDay.tasks.lastOrNull()
                    if (lastTask != null) {
                        lastTask.descriptionLines += trimmed
                    }
                    continue
                }

                val uncheckedMatch = UNCHECKED_TASK_REGEX.matchEntire(rawLine)
                if (uncheckedMatch != null) {
                    val body = uncheckedMatch.groupValues[1].trim()
                    if (body.isBlank()) {
                        errors += ParseValidationError(
                            lineNumber,
                            "Day ${activeDay.dayNumber} contains an empty task item."
                        )
                    } else {
                        val (taskTitle, durationMinutes, durationError) = parseTaskTextAndDuration(body, lineNumber)
                        if (durationError != null) {
                            errors += durationError
                        } else if (taskTitle.isBlank()) {
                            errors += ParseValidationError(
                                lineNumber,
                                "Day ${activeDay.dayNumber} contains a task without a description."
                            )
                        } else {
                            activeDay.tasks += MutableTaskBuilder(
                                sortOrder = activeDay.tasks.size + 1,
                                title = taskTitle,
                                estimatedMinutes = durationMinutes,
                                lineNumber = lineNumber
                            )
                        }
                    }
                    continue
                }

                if (CHECKED_TASK_REGEX.matches(rawLine)) {
                    errors += ParseValidationError(
                        lineNumber,
                        "Tasks in imported Markdown modules must be unchecked ('- [ ]'), not pre-checked ('- [x]')."
                    )
                    continue
                }

                if (MALFORMED_CHECKBOX_REGEX.matches(rawLine) || UNSUPPORTED_TOP_BULLET_REGEX.matches(rawLine)) {
                    errors += ParseValidationError(
                        lineNumber,
                        "Invalid task syntax '$trimmed'. Use unchecked Markdown checkboxes: '- [ ] Task description'."
                    )
                    continue
                }
            }
        }

        // Document-level validations
        if (moduleTitle.isNullOrBlank()) {
            errors += ParseValidationError(
                null,
                "Missing module title. Add a top-level heading such as '# Module: Your Module Name'."
            )
        }

        if (days.isEmpty()) {
            errors += ParseValidationError(
                null,
                "No valid days found. Add day sections starting with '## Day 1 — Topic Title'."
            )
        } else {
            validateDaySequenceAndTasks(days, declaredTotalDays, errors)
        }

        if (errors.isNotEmpty()) {
            return ParseResult.Failure(errors)
        }

        val parsedDays = days.map { dayBuilder ->
            val tasks = dayBuilder.tasks.map { taskBuilder ->
                ParsedTask(
                    sortOrder = taskBuilder.sortOrder,
                    title = taskBuilder.title,
                    description = taskBuilder.descriptionLines
                        .takeIf { it.isNotEmpty() }
                        ?.joinToString("\n"),
                    estimatedMinutes = taskBuilder.estimatedMinutes,
                    lineNumber = taskBuilder.lineNumber
                )
            }
            val totalMinutes = tasks.mapNotNull { it.estimatedMinutes }.takeIf { it.isNotEmpty() }?.sum()
            ParsedDay(
                dayNumber = dayBuilder.dayNumber,
                title = dayBuilder.title,
                topic = dayBuilder.title,
                estimatedMinutes = totalMinutes,
                tasks = tasks,
                lineNumber = dayBuilder.lineNumber
            )
        }

        // Verify deterministic task ID uniqueness across the entire module
        val sampleModuleId = "validation_module"
        val generatedTaskIds = HashSet<String>()
        for (day in parsedDays) {
            for (task in day.tasks) {
                val id = ModuleIdGenerator.taskId(sampleModuleId, day.dayNumber, task.sortOrder)
                if (!generatedTaskIds.add(id)) {
                    return ParseResult.Failure(
                        listOf(
                            ParseValidationError(
                                task.lineNumber,
                                "Duplicate task identifier generated for Day ${day.dayNumber}, task ${task.sortOrder}."
                            )
                        )
                    )
                }
            }
        }

        val module = ParsedModule(
            title = moduleTitle!!,
            description = descriptionParts.joinToString(" ").trim(),
            declaredTotalDays = declaredTotalDays,
            days = parsedDays
        )

        val preview = ImportPreview(
            moduleTitle = module.title,
            description = module.description,
            totalDays = module.totalDays,
            totalTasks = module.totalTasks,
            maxTasksPerDay = module.maxTasksPerDay,
            firstDayTitle = module.days.first().title,
            lastDayTitle = module.days.last().title,
            sourceFileName = sourceFileName
        )

        return ParseResult.Success(
            module = module,
            preview = preview,
            rawMarkdown = normalized
        )
    }

    private fun validateDaySequenceAndTasks(
        days: List<MutableDayBuilder>,
        declaredTotalDays: Int?,
        errors: MutableList<ParseValidationError>
    ) {
        val seenDayNumbers = mutableMapOf<Int, Int>()
        for (day in days) {
            val previousLine = seenDayNumbers.putIfAbsent(day.dayNumber, day.lineNumber)
            if (previousLine != null) {
                errors += ParseValidationError(
                    day.lineNumber,
                    "Duplicate day number: Day ${day.dayNumber} was already defined on line $previousLine."
                )
            }
        }

        // Check sequential numbering starting at 1
        if (days.first().dayNumber != 1) {
            errors += ParseValidationError(
                days.first().lineNumber,
                "Day numbering must begin at Day 1, but found Day ${days.first().dayNumber}."
            )
        } else {
            var expected = 1
            for (day in days) {
                if (day.dayNumber > expected) {
                    errors += ParseValidationError(
                        day.lineNumber,
                        "Day $expected is missing. Expected sequential day numbering."
                    )
                    expected = day.dayNumber + 1
                } else if (day.dayNumber < expected && !seenDayNumbers.containsKey(day.dayNumber)) {
                    errors += ParseValidationError(
                        day.lineNumber,
                        "Day ${day.dayNumber} is out of order. Expected Day $expected."
                    )
                } else if (day.dayNumber == expected) {
                    expected++
                }
            }
        }

        // Cross-check optional "> Total Days: N" metadata
        if (declaredTotalDays != null && declaredTotalDays != days.size) {
            errors += ParseValidationError(
                null,
                "Declared Total Days ($declaredTotalDays) does not match actual parsed day count (${days.size})."
            )
        }

        // Validate task counts per day (1..4, never silently truncate)
        for (day in days) {
            val count = day.tasks.size
            if (count < MIN_TASKS_PER_DAY) {
                errors += ParseValidationError(
                    day.lineNumber,
                    "Day ${day.dayNumber} has no tasks. Each day must contain between $MIN_TASKS_PER_DAY and $MAX_TASKS_PER_DAY tasks."
                )
            } else if (count > MAX_TASKS_PER_DAY) {
                errors += ParseValidationError(
                    day.lineNumber,
                    "Day ${day.dayNumber} contains $count tasks. The maximum supported limit is $MAX_TASKS_PER_DAY. Please correct the Markdown file."
                )
            }
        }
    }

    private fun parseTaskTextAndDuration(
        rawBody: String,
        lineNumber: Int
    ): Triple<String, Int?, ParseValidationError?> {
        val durationMatch = DURATION_SUFFIX_REGEX.matchEntire(rawBody)
        if (durationMatch != null) {
            val title = durationMatch.groupValues[1].trim()
            val minutes = durationMatch.groupValues[2].toIntOrNull()
            if (minutes == null || minutes <= 0 || minutes > MAX_DURATION_MINUTES) {
                return Triple(
                    title,
                    null,
                    ParseValidationError(
                        lineNumber,
                        "Invalid task duration '${durationMatch.groupValues[2]} min'. Duration must be between 1 and $MAX_DURATION_MINUTES minutes."
                    )
                )
            }
            return Triple(title, minutes, null)
        }

        val invalidDurationMatch = INVALID_DURATION_SUFFIX_REGEX.matchEntire(rawBody)
        if (invalidDurationMatch != null) {
            val badToken = invalidDurationMatch.groupValues[2]
            return Triple(
                invalidDurationMatch.groupValues[1].trim(),
                null,
                ParseValidationError(
                    lineNumber,
                    "Invalid task duration '$badToken min'. Expected a positive number of minutes."
                )
            )
        }

        return Triple(rawBody.trim(), null, null)
    }

    private class MutableDayBuilder(
        val dayNumber: Int,
        val title: String,
        val lineNumber: Int,
        val tasks: MutableList<MutableTaskBuilder> = mutableListOf()
    )

    private class MutableTaskBuilder(
        val sortOrder: Int,
        val title: String,
        val estimatedMinutes: Int?,
        val lineNumber: Int,
        val descriptionLines: MutableList<String> = mutableListOf()
    )
}
