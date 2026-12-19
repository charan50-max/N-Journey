package com.firmwarejourney.app.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownModuleParserTest {

    private val parser = MarkdownModuleParser()

    private fun buildValidMarkdown(dayCount: Int, tasksPerDay: Int = 4): String = buildString {
        appendLine("# Module: Embedded Firmware & IoT Engineering")
        appendLine()
        appendLine("> Description: A $dayCount-day learning roadmap for embedded firmware.")
        appendLine("> Total Days: $dayCount")
        appendLine()
        for (day in 1..dayCount) {
            appendLine("## Day $day — Topic for Day $day")
            appendLine()
            for (t in 1..tasksPerDay) {
                appendLine("- [ ] Day $day Task $t — ${15 + t * 5} min")
            }
            appendLine()
        }
    }

    @Test
    fun `1_valid 365-day Markdown file parses cleanly`() {
        val md = buildValidMarkdown(dayCount = 365, tasksPerDay = 4)
        val result = parser.parse(md, "embedded_firmware_365_days.md")

        assertTrue("Expected Success, got $result", result is ParseResult.Success)
        val success = result as ParseResult.Success
        assertEquals("Embedded Firmware & IoT Engineering", success.module.title)
        assertEquals(365, success.module.totalDays)
        assertEquals(1460, success.module.totalTasks)
        assertEquals(4, success.module.maxTasksPerDay)
        assertEquals("Topic for Day 1", success.preview.firstDayTitle)
        assertEquals("Topic for Day 365", success.preview.lastDayTitle)
    }

    @Test
    fun `2_valid shorter module with varied separators and task counts parses cleanly`() {
        val md = """
            # RTOS Essentials

            > Description: Quick 3-day primer
            > covering tasks, queues, and mutexes.

            ## Day 1: Tasks and Scheduling
            - [ ] Read scheduler overview — 20 min
            - [ ] Create two blinking tasks (30 min)

            ## Day 2 - Queues and Semaphores
            - [ ] Pass sensor readings over a queue

            ## Day 3 – Synchronization
            - [ ] Implement a mutex around UART logging — 25 min
            - [ ] Test priority inversion scenario — 35 min
            - [ ] Document findings — 15 min
        """.trimIndent()

        val result = parser.parse(md, "rtos.MD")
        assertTrue(result is ParseResult.Success)
        val success = result as ParseResult.Success
        assertEquals("RTOS Essentials", success.module.title)
        assertEquals("Quick 3-day primer covering tasks, queues, and mutexes.", success.module.description)
        assertEquals(3, success.module.totalDays)
        assertEquals(6, success.module.totalTasks)
        assertEquals(3, success.module.maxTasksPerDay)
        assertEquals(20, success.module.days[0].tasks[0].estimatedMinutes)
        assertEquals(30, success.module.days[0].tasks[1].estimatedMinutes)
        assertNull(success.module.days[1].tasks[0].estimatedMinutes)
    }

    @Test
    fun `3_invalid file extensions are strictly rejected and uppercase MD is accepted`() {
        assertTrue(MarkdownFileValidator.isSupportedMarkdownFileName("roadmap.md"))
        assertTrue(MarkdownFileValidator.isSupportedMarkdownFileName("ROADMAP.MD"))
        assertTrue(MarkdownFileValidator.isSupportedMarkdownFileName("my.firmware.Md"))

        val rejected = listOf(
            "roadmap.txt",
            "roadmap.pdf",
            "roadmap.doc",
            "roadmap.docx",
            "roadmap.csv",
            "roadmap.json",
            "roadmap.html",
            "roadmap.xml",
            "roadmap.markdown",
            "roadmap",
            ".md",
            ""
        )
        for (fileName in rejected) {
            assertFalse("Should reject $fileName", MarkdownFileValidator.isSupportedMarkdownFileName(fileName))
            val result = parser.parse(buildValidMarkdown(1), fileName)
            assertTrue("Parser should fail for $fileName", result is ParseResult.Failure)
        }
    }

    @Test
    fun `4_missing module title is rejected`() {
        val md = """
            ## Day 1 — Introduction
            - [ ] Read chapter 1
        """.trimIndent()

        val result = parser.parse(md, "no_title.md")
        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertTrue(failure.errors.any { it.message.contains("Missing module title", ignoreCase = true) })
    }

    @Test
    fun `5_missing Day 1 is rejected`() {
        val md = """
            # Module: Embedded C

            ## Day 2 — Pointers
            - [ ] Learn pointers
        """.trimIndent()

        val result = parser.parse(md, "missing_day1.md")
        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertTrue(failure.errors.any { it.message.contains("Day 1", ignoreCase = true) })
    }

    @Test
    fun `6_duplicate day number is rejected with line number`() {
        val md = """
            # Module: Embedded C

            ## Day 1 — Basics
            - [ ] Task A

            ## Day 1 — Duplicate Basics
            - [ ] Task B
        """.trimIndent()

        val result = parser.parse(md, "dup_day.md")
        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        val dupError = failure.errors.firstOrNull { it.message.contains("Duplicate day number", ignoreCase = true) }
        assertNotNull(dupError)
        assertEquals(6, dupError!!.lineNumber)
    }

    @Test
    fun `7_missing intermediate day number is rejected with exact missing day message`() {
        val md = """
            # Module: Embedded C

            ## Day 1 — Intro
            - [ ] Task 1

            ## Day 3 — Skipped Day 2
            - [ ] Task 1
        """.trimIndent()

        val result = parser.parse(md, "gap.md")
        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertTrue(
            failure.errors.any {
                it.message == "Day 2 is missing. Expected sequential day numbering."
            }
        )
    }

    @Test
    fun `8_day with zero tasks is rejected`() {
        val md = """
            # Module: Embedded C

            ## Day 1 — Empty Day

            ## Day 2 — Valid Day
            - [ ] Task 1
        """.trimIndent()

        val result = parser.parse(md, "empty_day.md")
        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertTrue(failure.errors.any { it.message.contains("Day 1 has no tasks") })
    }

    @Test
    fun `9_day with more than four tasks is rejected and never truncated`() {
        val md = """
            # Module: Embedded C

            ## Day 1 — Overloaded Day
            - [ ] Task 1
            - [ ] Task 2
            - [ ] Task 3
            - [ ] Task 4
            - [ ] Task 5
        """.trimIndent()

        val result = parser.parse(md, "five_tasks.md")
        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertTrue(
            failure.errors.any {
                it.message == "Day 1 contains 5 tasks. The maximum supported limit is 4. Please correct the Markdown file."
            }
        )
    }

    @Test
    fun `10_invalid task format and pre-checked tasks are rejected with line numbers`() {
        val mdPreChecked = """
            # Module: Embedded C

            ## Day 1 — Intro
            - [x] Already done task
        """.trimIndent()
        val r1 = parser.parse(mdPreChecked, "checked.md")
        assertTrue(r1 is ParseResult.Failure)
        assertEquals(4, (r1 as ParseResult.Failure).errors.first().lineNumber)

        val mdBadBullet = """
            # Module: Embedded C

            ## Day 1 — Intro
            - Plain bullet without checkbox
        """.trimIndent()
        val r2 = parser.parse(mdBadBullet, "bad_bullet.md")
        assertTrue(r2 is ParseResult.Failure)
        assertEquals(4, (r2 as ParseResult.Failure).errors.first().lineNumber)
    }

    @Test
    fun `11_empty task title is rejected`() {
        val md = """
            # Module: Embedded C

            ## Day 1 — Intro
            - [ ]    
        """.trimIndent()

        val result = parser.parse(md, "empty_task.md")
        assertTrue(result is ParseResult.Failure)
        val failure = result as ParseResult.Failure
        assertTrue(failure.errors.any { it.message.contains("empty task", ignoreCase = true) })
    }

    @Test
    fun `12_extra blank lines and indented task descriptions do not count as extra tasks`() {
        val md = """


            # Module: STM32 Bare Metal



            ## Day 1 — Clock Tree

            - [ ] Study HSE and PLL configuration — 30 min
              Read RM0090 Section 6.2
              Note max SYSCLK frequency
            - [ ] Configure Flash wait states — 20 min
            - [ ] Enable AHB1 peripheral clock — 15 min
            - [ ] Verify clock on MCO pin — 25 min


        """.trimIndent()

        val result = parser.parse(md, "stm32.md")
        assertTrue(result is ParseResult.Success)
        val success = result as ParseResult.Success
        assertEquals(4, success.module.days[0].tasks.size)
        assertEquals(
            "Read RM0090 Section 6.2\nNote max SYSCLK frequency",
            success.module.days[0].tasks[0].description
        )
        assertEquals(90, success.module.days[0].estimatedMinutes)
    }

    @Test
    fun `13_unicode characters, BOM, and long titles parse cleanly`() {
        val longTitle = "Deep Dive into Cortex-M4 Interrupt Latency, Tail-Chaining, and NVIC Priority Grouping — μs Timing Analysis"
        val md = "\uFEFF# Module: Embedded Firmware — 日本語 & Ω/μs Edition\r\n\r\n" +
            "## Day 1 — $longTitle\r\n" +
            "- [ ] Measure 10μs ISR jitter on oscilloscope — 45 min\r\n"

        val result = parser.parse(md, "unicode.md")
        assertTrue(result is ParseResult.Success)
        val success = result as ParseResult.Success
        assertEquals("Embedded Firmware — 日本語 & Ω/μs Edition", success.module.title)
        assertEquals(longTitle, success.module.days[0].title)
        assertEquals("Measure 10μs ISR jitter on oscilloscope", success.module.days[0].tasks[0].title)
        assertEquals(45, success.module.days[0].tasks[0].estimatedMinutes)
    }

    @Test
    fun `14_empty file, invalid durations, and mismatched Total Days are rejected`() {
        assertTrue(parser.parse("   \n\t ", "empty.md") is ParseResult.Failure)

        val badDuration = """
            # Module: Test
            ## Day 1 — Intro
            - [ ] Study GPIO — 0 min
        """.trimIndent()
        assertTrue(parser.parse(badDuration, "bad_dur.md") is ParseResult.Failure)

        val mismatchedTotal = """
            # Module: Test
            > Total Days: 10
            ## Day 1 — Intro
            - [ ] Study GPIO — 20 min
        """.trimIndent()
        assertTrue(parser.parse(mismatchedTotal, "mismatch.md") is ParseResult.Failure)
    }

    @Test
    fun `15_deterministic IDs match documented format`() {
        assertEquals("module_001_day_001", ModuleIdGenerator.dayId("module_001", 1))
        assertEquals("module_001_day_042", ModuleIdGenerator.dayId("module_001", 42))
        assertEquals("module_001_day_365_task_004", ModuleIdGenerator.taskId("module_001", 365, 4))
    }

    @Test
    fun `16_repository sample_embedded_module_md passes full validation`() {
        val sampleFile = java.io.File("../sample_embedded_module.md")
        if (sampleFile.exists()) {
            val result = parser.parse(sampleFile.readText(Charsets.UTF_8), sampleFile.name)
            assertTrue("Expected sample_embedded_module.md to pass validation, got $result", result is ParseResult.Success)
            val success = result as ParseResult.Success
            assertEquals(5, success.module.totalDays)
            assertEquals(19, success.module.totalTasks)
            assertEquals(4, success.module.maxTasksPerDay)
        }
    }

    @Test
    fun `17_in_app prescribed template passes full validation`() {
        val result = parser.parse(ModuleTemplates.PRESCRIBED_MD_TEMPLATE, "template.md")
        assertTrue("Expected prescribed template to pass validation, got $result", result is ParseResult.Success)
        val success = result as ParseResult.Success
        assertEquals(3, success.module.totalDays)
        assertEquals(11, success.module.totalTasks)
    }
}
