# N-Journey — AI Roadmap Generator Prompt & Prescribed `.md` Template

Use the custom prompt below with any AI assistant (Gemini, ChatGPT, Claude, etc.) to generate a complete, self-paced, validator-ready `.md` roadmap file for **N-Journey**.

---

## 1. Custom Prompt for Your AI Agent

Copy and paste this prompt into your AI assistant, replacing the bracketed `[...]` fields:

```text
You are an expert curriculum designer. Generate a complete, self-paced, strictly formatted Markdown (.md) learning roadmap compatible with the N-Journey Android app.

TOPIC: [Replace with your topic, e.g., Embedded Firmware & IoT Engineering]
SKILL LEVEL: [Replace, e.g., Beginner to Intermediate]
TOTAL NODES: [Replace, e.g., 30 or 365]

STRICT FORMATTING RULES (MUST FOLLOW EXACTLY — N-Journey validates every line):
1. Output ONLY raw Markdown (no intro or outro text outside the Markdown). Save as a `.md` file.
2. Line 1 MUST be a single H1 module heading:
   `# Module: <Module Title>`
3. Immediately follow with metadata blockquotes:
   `> Description: <1-2 sentence description>`
   `> Total Nodes: <exact integer matching the number of nodes>`
4. Every node MUST use an H2 heading numbered sequentially starting at Node 1 with NO gaps and NO duplicates:
   `## Node 1 — <Node Topic Title>`
   `## Node 2 — <Node Topic Title>`
   ...up to `## Node <TOTAL NODES> — <Node Topic Title>`
5. Under each node heading, include between 1 and 4 (MAXIMUM 4) top-level UNCHECKED checkbox tasks using this exact syntax:
   `- [ ] <Actionable task description>`
6. Do NOT include time estimates or durations (no "25 min", "30 min", etc.) — keep tasks self-paced.
7. NEVER include more than 4 tasks in any node.
8. NEVER use checked boxes (`- [x]`) or plain bullets (`- Task`) at the top level inside a node section.
9. Optional task notes/resources MUST be indented by 2 spaces under their parent task so they do not count as extra tasks.
10. Ensure tasks progress logically from fundamentals to hands-on projects.
```

---

## 2. Prescribed `.md` Template

If you prefer to write or edit your roadmap manually, follow this exact structure (note: N-Journey also accepts `## Day N` for backwards compatibility):

```markdown
# Module: Your Learning Roadmap Title

> Description: A concise summary of your learning goal and target skill level.
> Total Nodes: 3

## Node 1 — Topic Name for Node 1

- [ ] First actionable task
  Optional indented note or sub-detail (does not count as an extra task).
- [ ] Second actionable task
- [ ] Third actionable task
- [ ] Fourth actionable task

## Node 2 — Topic Name for Node 2

- [ ] First actionable task
- [ ] Second actionable task
- [ ] Third actionable task

## Node 3 — Topic Name for Node 3

- [ ] First actionable task
- [ ] Second actionable task
- [ ] Third actionable task
- [ ] Fourth actionable task
```

> **Tip**: Save the file with a `.md` extension (e.g., `my_roadmap.md`), copy it to your phone's **Downloads** folder, open **N-Journey**, and tap **+ Create Module**.
>
> **Download N-Journey**: https://charan50-max.github.io/N-Journey/
