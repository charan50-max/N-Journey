# J-map — AI Roadmap Generator Prompt & Prescribed `.md` Template

Use the custom prompt below with any AI assistant (Gemini, ChatGPT, Claude, etc.) to generate a complete, validator-ready `.md` roadmap file for **J-map**.

---

## 1. Custom Prompt for Your AI Agent

Copy and paste this prompt into your AI assistant, replacing the bracketed `[...]` fields:

```text
You are an expert curriculum designer. Generate a complete, strictly formatted Markdown (.md) learning roadmap compatible with the J-map Android app.

TOPIC: [Replace with your topic, e.g., Embedded Firmware & IoT Engineering]
SKILL LEVEL: [Replace, e.g., Beginner to Intermediate]
TOTAL DAYS: [Replace, e.g., 30 or 365]
DAILY STUDY BUDGET: [Replace, e.g., 2 hours/day]

STRICT FORMATTING RULES (MUST FOLLOW EXACTLY — J-map validates every line):
1. Output ONLY raw Markdown (no intro or outro text outside the Markdown). Save as a `.md` file.
2. Line 1 MUST be a single H1 module heading:
   `# Module: <Module Title>`
3. Immediately follow with metadata blockquotes:
   `> Description: <1-2 sentence description>`
   `> Total Days: <exact integer matching the number of days>`
4. Every day MUST use an H2 heading numbered sequentially starting at Day 1 with NO gaps and NO duplicates:
   `## Day 1 — <Day Topic Title>`
   `## Day 2 — <Day Topic Title>`
   ...up to `## Day <TOTAL DAYS> — <Day Topic Title>`
5. Under each day heading, include between 1 and 4 (MAXIMUM 4) top-level UNCHECKED checkbox tasks using this exact syntax:
   `- [ ] <Actionable task description> — <minutes> min`
6. NEVER include more than 4 tasks in any day.
7. NEVER use checked boxes (`- [x]`) or plain bullets (`- Task`) at the top level inside a day section.
8. Optional task notes/resources MUST be indented by 2 spaces under their parent task so they do not count as extra tasks.
9. Every duration must be a positive integer in minutes (e.g. `— 25 min`).
10. Ensure tasks progress logically from fundamentals to hands-on projects.
```

---

## 2. Prescribed `.md` Template

If you prefer to write or edit your roadmap manually, follow this exact structure:

```markdown
# Module: Your Learning Roadmap Title

> Description: A concise summary of your learning goal and target skill level.
> Total Days: 3

## Day 1 — Topic Name for Day 1

- [ ] First actionable task — 25 min
  Optional indented note or sub-detail (does not count as an extra task).
- [ ] Second actionable task — 30 min
- [ ] Third actionable task — 35 min
- [ ] Fourth actionable task — 30 min

## Day 2 — Topic Name for Day 2

- [ ] First actionable task — 30 min
- [ ] Second actionable task — 30 min
- [ ] Third actionable task — 40 min

## Day 3 — Topic Name for Day 3

- [ ] First actionable task — 25 min
- [ ] Second actionable task — 35 min
- [ ] Third actionable task — 30 min
- [ ] Fourth actionable task — 30 min
```

> **Tip**: Save the file with a `.md` extension (e.g., `my_roadmap.md`), copy it to your phone's **Downloads** folder, open **J-map**, and tap **+ Create Module**.
