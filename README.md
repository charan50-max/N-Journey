# N-Journey — Offline Markdown-Driven Sequential Learning Tracker

**N-Journey** is a minimal, offline-first native Android application built with Kotlin, Jetpack Compose, Material 3, Room SQLite, DataStore, and a zero-battery native home-screen widget (`AppWidgetProvider`).

Import any complete self-paced learning roadmap from a single local Markdown (`.md`) file—such as a 365-node Embedded Firmware & IoT Engineering roadmap—convert it automatically into a sequential task queue (maximum 4 tasks per Node), complete tasks directly from the app or your `4 × 2` home-screen widget, and track your consistency on a Flo-style monthly contribution calendar.

---

## Download & Install (1-Tap)

- **Official Download Page**: **[https://charan50-max.github.io/F-journey/](https://charan50-max.github.io/F-journey/)**
- **Direct 1-Tap APK Download**: **[Download N-Journey-latest.apk (1.3 MB)](https://github.com/charan50-max/F-journey/releases/latest/download/N-Journey-latest.apk)**
- **All GitHub Releases**: **[GitHub Releases](https://github.com/charan50-max/F-journey/releases)** (or [`releases/N-Journey-v1.0.0-release.apk`](releases/N-Journey-v1.0.0-release.apk))

1. Tap the download link on your Android phone (Android 8.0 / API 26+).
2. Open the downloaded `.apk`. If prompted, allow **Install unknown apps** for your browser or file manager, then tap **Install**.
3. When a newer version is published on GitHub Releases, N-Journey automatically displays a quiet **Update available** banner at the bottom of the app whenever you are online.

---

## 1. Project Overview

- **Zero manual task entry**: Import one `.md` file to preload up to 365+ sequential Nodes and 1,460+ tasks in a single atomic local transaction.
- **Self-paced sequential queue**: Shows only the current unlocked Node (≤4 tasks). Checking the final task keeps you on the current Node so an accidental tap can be immediately undone—then tap **Proceed to Node N+1 →** to unlock the next Node.
- **Multiple independent modules**: Import multiple `.md` roadmaps, switch active modules cleanly, archive, reset, or delete individually.
- **System-adaptive UI & Widget**: Both the app and home-screen widget automatically follow Android's System Light / Dark mode with zero manual configuration.
- **Built-in `.md` Template & AI Prompt**: One-tap copy inside the app (**Modules → Get .md Template & AI Roadmap Prompt**) or see [`AI_ROADMAP_PROMPT.md`](AI_ROADMAP_PROMPT.md).
- **Animated First-Time Walkthrough**: Interactive 4-slide onboarding explaining N-Journey's workflow, replayable anytime in **Settings → Replay App Walkthrough**.

---

## 2. Offline Architecture & Privacy

All core functionality runs **100% locally on your Android device** (verified in Airplane Mode):

- No backend server, no cloud database, no login or account, no ads, no analytics, and no telemetry.
- `android:allowBackup="false"` keeps your local Room database off cloud auto-backup.
- Imported `.md` files are copied immediately into private app storage (`filesDir/modules/<moduleId>.md`) with canonical path-traversal guards and a 10 MB streaming OOM cap.
- **Optional GitHub Update Check**: Uses `android.permission.INTERNET` and `ACCESS_NETWORK_STATE` strictly for a single foreground-only, read-only `GET https://api.github.com/repos/charan50-max/F-journey/releases/latest` request when online. Zero user data is sent, download URLs are strictly allowlisted to this GitHub repository, and when offline it silently skips.

---

## 3. Technology Stack

| Layer | Technology |
|---|---|
| Language | Kotlin `2.1.20` |
| UI | Jetpack Compose + Material 3 (System Light/Dark) |
| Local Database | Room `2.7.1` (SQLite) with exported schema (`app/schemas/`) |
| Preferences | Jetpack DataStore Preferences |
| Home-Screen Widget | Native `AppWidgetProvider` + `RemoteViews` (0% idle battery drain) |
| Architecture | MVVM + Repository Pattern + `AppContainer` |
| Reactivity & Async | Kotlin Coroutines + `Flow` / `StateFlow` |
| Navigation | Navigation Compose |
| Backup Serialization | `kotlinx.serialization` JSON (schema v1) |
| Testing | JUnit 4 + Robolectric + Room in-memory + Compose UI Instrumented Tests |
| Build System | Gradle `8.14` Kotlin DSL + Version Catalog (`gradle/libs.versions.toml`) |

---

## 4. Module Creation & Prescribed Markdown Syntax

Only `.md` files (case-insensitive) are accepted as module input via Android's Storage Access Framework (SAF). `.txt`, `.pdf`, `.doc`, `.docx`, `.csv`, `.json`, `.html`, `.xml`, and `.markdown` are strictly rejected.

### Prescribed `.md` Format

```markdown
# Module: Embedded Firmware & IoT Engineering

> Description: A self-paced beginner-to-intermediate learning roadmap.
> Total Nodes: 3

## Node 1 — Introduction to C Programming

- [ ] Understand variables and fixed-width data types
  Optional indented note (2+ spaces) — does not count as an extra task.
- [ ] Study bitwise operators and expressions
- [ ] Write three beginner C programs
- [ ] Solve five practice exercises

## Node 2 — Pointers and Memory Layout

- [ ] Review pointer declaration and dereferencing
- [ ] Study stack vs heap vs static memory
- [ ] Practice volatile and const qualifiers
```

- **Backwards compatibility**: Both `## Node N — Title` / `> Total Nodes: N` and legacy `## Day N — Title` / `> Total Days: N` are supported.
- **Supported separators**: em-dash (`—`), en-dash (`–`), hyphen (`-`), or colon (`:`).
- **Templates included**: [`365_day_module_template.md`](365_day_module_template.md), [`sample_embedded_module.md`](sample_embedded_module.md), and [`AI_ROADMAP_PROMPT.md`](AI_ROADMAP_PROMPT.md).

---

## 5. Markdown Validation (13 Rules)

Every `.md` file is fully validated before import—invalid files are rejected with line numbers and **never** partially imported or silently truncated:

1. File extension must be `.md` (case-insensitive) and non-empty.
2. Top-level `# ` module title must exist and be non-blank.
3. At least 1 Node must exist.
4. Every Node heading must have a valid positive integer number.
5. Node numbers must be unique (duplicate line number reported).
6. Node numbering must begin at `1`.
7. Node numbers must be strictly sequential (`1..N`, reporting exact missing Node).
8. Every Node must have a non-blank title.
9. Every Node must contain at least `1` task.
10. No Node may contain more than `4` top-level tasks (e.g., `Day 42 contains 5 tasks. The maximum supported limit is 4.`).
11. Every task must have meaningful non-blank text.
12. All imported tasks must be unchecked (`- [ ]`), never pre-checked (`- [x]`) or plain bullets.
13. Optional `> Total Nodes:` metadata (if declared) must match actual parsed count, and optional durations (if provided) must be valid positive integers.

---

## 6. Sequential Queue Algorithm & Accidental-Tap Protection

```text
NODE 1 (Unlocked)
  ├── Check tasks 1..4 (each false → true logs a CompletionEvent)
  ├── At 4/4: stays on Node 1 so accidental taps can be unchecked immediately
  └── User explicitly taps "Proceed to Node 2 →"
        ↓
NODE 2 (Unlocked) ... → NODE N → MODULE COMPLETED
```

- Future Nodes remain `LOCKED` and non-interactive.
- Calendar dates **never** unlock Nodes—spend as many calendar days on one Node as needed, or complete multiple Nodes in a single day.
- Queue state is validated and reconciled against actual task completion rows in Room so restarts or reboots never corrupt progress.

---

## 7. Local Database Schema (Room SQLite)

| Table | Purpose |
|---|---|
| `modules` | Module metadata, total Nodes/tasks, active & archived flags, private `.md` path |
| `module_days` | Sequential Node records (`LOCKED` / `UNLOCKED` / `COMPLETED`), `CASCADE` FK to `modules`, unique index `(moduleId, dayNumber)` |
| `module_tasks` | Individual tasks (`sortOrder` 1..4), completion flag & timestamp, `CASCADE` FKs, composite indexes |
| `queue_state` | Active queue pointer (`currentDayNumber`, `isCompleted`, `lastUpdatedAt`), `CASCADE` FK |
| `completion_events` | Historical task-completion log (`localDate` `YYYY-MM-DD`, `completedAt`) powering the Activity calendar |

Exported Room schema lives in [`app/schemas/`](app/schemas/com.firmwarejourney.app.data.local.FirmwareJourneyDatabase/1.json) for safe migrations across updates.

---

## 8. Progress Calculation

All metrics are computed live from Room SQLite (single indexed SQL aggregate query for module lists):

- **Node Progress**: `round(completedTasksInNode / totalTasksInNode × 100)%`
- **Overall Progress**: `completedTasksInModule / totalTasksInModule × 100` (displayed to 1 decimal place, e.g., `21.1%`)

---

## 9. Activity Contribution Calendar

- **Flo-style monthly calendar** starting from the month you first opened N-Journey (`first_launch_date` stored in DataStore), eliminating empty past months before installation.
- Uses **GitHub rounded squares** and the **5-level GitHub green intensity palette** (`0`, `1`, `2`, `3`, `4+` completed tasks per local date), `TODAY` badge, and tap-to-inspect date details (`19 December 2026 — 4 tasks completed`).
- Purely historical visualization—never controls queue unlocking.

---

## 10. Home-Screen Widget Architecture & Sizing

- **Zero-battery native `AppWidgetProvider` + `RemoteViews`**: No WorkManager background workers, no `WAKE_LOCK`, no `FOREGROUND_SERVICE`, and `updatePeriodMillis="0"`. Consumes **0% CPU while idle**.
- **Shared Room Database**: Widget reads directly from Room (active Node's 4 tasks + indexed counts only) and writes through `QueueEngine` via explicit `PendingIntent.getBroadcast`, keeping all widget instances and the app 100% synchronized.
- **Target Footprint**: `4 × 2` launcher cells (`targetCellWidth="4"`, `targetCellHeight="2"`, `minWidth="250dp"`, `minHeight="110dp"`, `minResizeWidth="210dp"`, `minResizeHeight="105dp"`), matching the Samsung One UI 4×2 calendar widget footprint.
- **Cross-OEM Support**: Tested on Samsung Galaxy A17 (One UI / Android 17) and hardened for Xiaomi/Redmi (MIUI/HyperOS), Vivo (FuntouchOS), Oppo/OnePlus (ColorOS), and Nothing OS (`includeFontPadding="false"`, explicit broadcast intents, `QUICKBOOT_POWERON` / `LOCKED_BOOT_COMPLETED` reboot recovery, and `onAppWidgetOptionsChanged` resize refresh).

### Adding the Widget
1. Long-press an empty space on your home screen → tap **Widgets**.
2. Find **N-Journey** (`4 × 2`) and drag it onto your home screen.
3. Tap any checkbox row directly from the home screen; when all tasks in the current Node are checked, tap **Proceed to Node N+1 →** at the bottom of the widget.

---

## 11. Local Backup & Restoration

Available under **Settings → Local Progress Backup** (strictly separated from `.md` module creation):

- **Export Backup**: Saves a versioned JSON snapshot (`firmware_journey_backup_YYYYMMDD.json`) containing all modules, Nodes, tasks, timestamps, queue states, completion events, private `.md` sources, and preferences via SAF.
- **Restore Backup**: Validates schema version, referential integrity, safe `moduleId` characters (anti-path-traversal), and max-4-task limits, shows a summary confirmation dialog, and restores atomically inside a Room transaction (preserving existing data if restoration fails).
- **Uninstall Notice**: Uninstalling an Android app erases its private local database—export a local backup before uninstalling or switching devices.

---

## 12. Build Instructions

### Prerequisites
- Android Studio (or JDK 21 + Android SDK Platform `android-36.1`)
- Set `sdk.dir` in `local.properties`

### Commands
```bash
# Run all 37 JVM unit tests
./gradlew testDebugUnitTest

# Build Debug APK
./gradlew assembleDebug

# Build R8-minified Release APK
./gradlew assembleRelease

# Run Compose UI instrumented tests on a connected Android device
./gradlew connectedDebugAndroidTest
```

### APK Output Paths
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Signed Release APK: `app/build/outputs/apk/release/app-release.apk` (also copied to `releases/N-Journey-v1.0.0-release.apk`)

---

## 13. Testing Summary

- **37 Automated JVM Unit Tests** (`./gradlew testDebugUnitTest`):
  - `MarkdownModuleParserTest` (17 tests: 365-node roadmap, shorter roadmaps, extension guard, missing title/Node 1, duplicates, gaps, 0 tasks, >4 tasks, pre-checked tasks, malformed bullets, Unicode/BOM, durations, sample & in-app templates)
  - `FirmwareJourneyRepositoryTest` (3 tests: 365-node / 1,460-task atomic SQLite import, multi-module isolation, isolated deletion)
  - `QueueEngineTest` (8 tests: Node 1 unlock, locked future Nodes, partial completion, accidental 4th-tap undo + explicit confirmation, restart reconciliation, independent queues, final module completion, calendar-date independence, reset)
  - `ProgressAndContributionTest` (5 tests: daily/overall percentages, level thresholds, completion event history, 365-day grid, Flo-style monthly calendar from install date)
  - `BackupManagerTest` (3 tests: full round-trip, corrupt JSON rejection, path-traversal rejection)
  - `GitHubUpdateCheckerTest` (2 tests: SemVer comparison, release APK selection & untrusted domain rejection)
- **Instrumented Compose UI Tests** (`./gradlew connectedDebugAndroidTest`): Verified passing on physical **Samsung Galaxy A17 (SM-A176B, Android 17)**.

---

## 14. Known Limitations

- **Launcher Grid Variance**: Android OEM launchers vary in grid cell pixel dimensions; `4 × 2` (`250dp × 110dp` default, resizable down to `210dp × 105dp`) adapts across 4-column and 5-column grids, and resizing is supported if a launcher uses unusually narrow cells.
- **Local-Only Persistence**: By design, there is no cloud sync—export a local backup file from Settings before uninstalling the app or changing phones.
- **GitHub Update Installation**: Tapping **Update** opens the signed GitHub Release APK in your browser so Android's system package installer handles installation safely without requiring background install permissions.
