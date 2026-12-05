# Frontend Architecture & UI Engineering Report (Final Review)
**Project 3: Online Examination System**  
**Role:** Member 1 — Frontend & UI/UX Specialist (`Chetanreddysai`)  
**Branch:** `feature/member-1-frontend-ui` → merged to `main`  
**Team Repository:** [Hack44/Qveto-Java-Team-Project-02](https://github.com/Hack44/Qveto-Java-Team-Project-02)  
**Personal Mirror:** [Chetanreddysai/Online-Examination-System-Qveto-](https://github.com/Chetanreddysai/Online-Examination-System-Qveto-)

---

## 1. Executive Summary & Frontend Scope

The Presentation Layer (`com.qveto.exam.ui`) is built natively with **Java Swing** using a strict, decoupled MVC-service boundary where UI views communicate exclusively with `AuthService` and `ExamService` (zero raw JDBC calls inside UI components) and execute mutations safely on the Swing Event Dispatch Thread (`SwingUtilities.invokeLater`).

Key engineering deliverables completed across the 25-day sprint include:
- **Centralized `CardLayout` Shell & Session Guards** (`MainFrame.java`) with window-close abandonment confirmation and minimum frame constraints (`860x580`).
- **Authenticated Portals & Role Routing** (`LoginPanel.java`, `RegisterPanel.java`, `UserProfileDialog.java`) with client-side validation feedback, demo quick-fill triggers, and MySQL connectivity diagnostics.
- **Timed Assessment Engine** (`TimedExamPanel.java`) featuring `javax.swing.Timer` 1-second ticks, warning/critical pulsing alerts, live completion progress bar, interactive Question Palette with status badges (`✓`, `⚑`, `★`), keyboard shortcuts (`A–D`, `1–4`, arrows, `F`), continuous autosave, session recovery, manual confirmation modal, and auto-timeout lockdown.
- **Results Scorecard & Anti-Leak Review** (`ExamResultPanel.java`, `AttemptReviewDialog.java`) featuring 4-card KPI decks, passing threshold gauges, outcome/keyword filtering, question inspection modals, and anti-leak answer key protection (`answerKeysRevealed`).
- **Administrator Analytics & CSV Export** (`AdminDashboardPanel.java`) featuring live KPI cards, 4-way concurrent filtering (Exam, Outcome, Score Bracket, Keyword Search), filtered breakdown inspection, and filtered CSV reporting.
- **Unified Design Polish Layer** (`UIStyleHelper.java`) delivering anti-aliased `RoundedBorder` cards/inputs, zebra-striped `JTable` styling, semantic `StatusBadgeCellRenderer`, and `TableEmptyStateContainer` zero-row placeholders.

---

## 2. UI Component Hierarchy & File Ownership

```text
src/main/java/com/qveto/exam/
├── Main.java                          # Swing EDT bootstrapper
├── util/
│   └── AppConstants.java              # Theme palette tokens, typography, CardLayout IDs
└── ui/
    ├── MainFrame.java                 # Root JFrame hosting CardLayout router & exit guards
    ├── UIStyleHelper.java             # RoundedBorder, Zebra/Badge renderers, Empty-State wrapper
    ├── LoginPanel.java                # Card 1: Sign-in form, DB badge & quick demo credentials
    ├── RegisterPanel.java             # Card 2: Student registration with regex & password validation
    ├── StudentDashboardPanel.java     # Card 3: Exam catalog, search filter, & graded attempt history
    ├── AdminDashboardPanel.java       # Card 4: Exam CRUD, Question Bank, Multi-filter Analytics & CSV
    ├── TimedExamPanel.java            # Card 5: Countdown timer, palette, autosave & dual submit locks
    ├── ExamResultPanel.java           # Card 6: Scorecard KPIs, outcome filters & answer protection
    ├── CreateExamDialog.java          # Modal: Exam configuration with boundary validation
    ├── AddQuestionDialog.java         # Modal: MCQ authoring (4 options, correct key, marks)
    ├── ExamDetailsDialog.java         # Modal: Pre-exam syllabus, duration & proctoring guidelines
    ├── UserProfileDialog.java         # Modal: Profile viewer and SHA-256 password update
    └── AttemptReviewDialog.java       # Modal: Historical attempt breakdown & question rationale
```

---

## 3. Navigation Flow & State Architecture

```mermaid
flowchart TD
    MF["MainFrame (CardLayout Root, Min 860x580)"]
    MF --> LP["LoginPanel (CARD_LOGIN)"]
    MF --> RP["RegisterPanel (CARD_REGISTER)"]
    MF --> SDP["StudentDashboardPanel (CARD_STUDENT_DASHBOARD)"]
    MF --> ADP["AdminDashboardPanel (CARD_ADMIN_DASHBOARD)"]
    MF --> TEP["TimedExamPanel (CARD_TIMED_EXAM)"]
    MF --> ERP["ExamResultPanel (CARD_RESULT)"]

    SDP -.-> EDD["ExamDetailsDialog"]
    SDP -.-> UPD1["UserProfileDialog"]
    SDP -.-> ARD1["AttemptReviewDialog"]

    ADP -.-> CED["CreateExamDialog"]
    ADP -.-> AQD["AddQuestionDialog"]
    ADP -.-> ARD2["AttemptReviewDialog"]
```

---

## 4. Screen Specifications & Behavioral Highlights

### 4.1. Timed Examination Engine (`TimedExamPanel.java`)
- **Countdown Timer (`javax.swing.Timer`, 1000 ms):**
  - **Standard (`> 300s`):** Navy badge (`#1E3A8A`)
  - **5-Minute Warning (`<= 300s`):** Amber badge (`#F59E0B`)
  - **1-Minute Urgent (`<= 60s`):** Crimson badge (`#EF4444`)
  - **Critical (`<= 30s`):** Alternating crimson pulse (`#EF4444` ↔ `#991B1B`), clamping at `⏱️ 00:00` before triggering automatic timeout submission (`AUTO_TIMEOUT`).
- **Interactive Question Palette:** Color-coded grid with glance badges (`✓` Answered, `⚑` Flagged, `★` Answered & Flagged), quick-jump controls (`Next Unanswered`, `Next Flagged`), and live summary metrics.
- **Dual Submission & Concurrency Safety:** Manual submission shows a pre-submit summary dialog; both `MANUAL` and `AUTO_TIMEOUT` invoke `lockAllControls()`, enforce idempotent guards (`isSubmissionLocked`, `lastSubmissionType`, `lastGradedResult`), and reject post-submission edits.
- **Session Recovery:** Resuming an active `ExamAttempt` restores persisted answers in bulk and syncs the autosave indicator (`● Saved` / `○ Cleared`).

### 4.2. Post-Exam Results & Attempt Analytics (`ExamResultPanel.java` & `AttemptReviewDialog.java`)
- **Scorecard Deck:** Outcome banner (`PASSED` / `FAILED`), candidate metadata bar, 4-card KPI grid (Score Earned, Percentage, Accuracy Breakdown, Final Outcome), and passing threshold `JProgressBar`.
- **Anti-Leak Answer Key Guard:** Controlled via `answerKeysRevealed`; when sealed (`false`), the Correct Answer column renders `🔒 Protected (Hidden)` and hides keys in inspection modals.
- **Review Filtering & Inspector:** Supports filtering by `All Questions`, `✔ Correct Only`, `✘ Incorrect Only`, `○ Skipped Only` plus real-time keyword search and step-through modal rationale inspection.

### 4.3. Administrator Analytics & Visual Polish (`AdminDashboardPanel.java` & `UIStyleHelper.java`)
- **4-Way Concurrent Filtering:** Filters submissions by Examination, Outcome (`Passed` / `Failed`), Score Bracket (`Distinction 80%+`, `Merit 50%–79%`, `Needs Attention <50%`), and live search keyword, dynamically updating Filtered Submissions, Mean Percentage, Pass Rate, and Highest Score KPIs.
- **Filtered CSV Export:** `exportFilteredResultsToCSV(File)` exports only the matching filtered rows.
- **UI Polish (`UIStyleHelper`):** Anti-aliased `RoundedBorder` (`12px` cards, `8px` inputs), zebra striping (`#FFFFFF` / `#F9FAFB`), semantic `StatusBadgeCellRenderer`, and `TableEmptyStateContainer` placeholders when tables have zero rows.

---

## 5. Theme & Design Tokens (`AppConstants.java`)

| Token | RGB / Hex Value | Usage |
| :--- | :--- | :--- |
| `COLOR_PRIMARY` | `#1E40AF` `(30, 64, 175)` | Deep Blue — top bars, primary CTAs, active headers |
| `COLOR_PRIMARY_HOVER` | `#1D4ED8` `(29, 78, 216)` | Interactive button hover emphasis |
| `COLOR_SECONDARY` | `#0D9488` `(13, 148, 136)` | Teal — Student portal bar & question bank accents |
| `COLOR_SUCCESS` | `#10B981` `(16, 185, 129)` | Emerald Green — Pass badges, CSV export, answered palette |
| `COLOR_WARNING` | `#F59E0B` `(245, 158, 11)` | Amber — 5-minute timer warning, flagged items, protected keys |
| `COLOR_DANGER` | `#EF4444` `(239, 68, 68)` | Red — Fail badges, 1-minute countdown alert, submit CTA |
| `COLOR_BACKGROUND` | `#F3F4F6` `(243, 244, 246)` | Light Gray — Application backdrop |
| `COLOR_CARD_BG` | `#FFFFFF` `(255, 255, 255)` | Pure White — Elevated card surfaces |
| `COLOR_TEXT_PRIMARY` | `#111827` `(17, 24, 39)` | Near Black — Primary body & table text |
| `COLOR_TEXT_MUTED` | `#6B7280` `(107, 114, 128)` | Neutral Gray — Subtitles & footer hints |
| `COLOR_BORDER` | `#E5E7EB` `(229, 231, 235)` | Soft Gray — Rounded card & table dividers |

---

## 6. Build & Verification Commands

### Compile & Launch Application
```cmd
run.bat
```
Or via PowerShell / terminal:
```powershell
javac -d bin -cp "src/main/resources;src/main/java" (Get-ChildItem -Path src/main/java -Filter *.java -Recurse | ForEach-Object { $_.FullName })
java -cp "bin;src/main/resources" com.qveto.exam.Main
```

### Compile & Run Automated Test Suite
```cmd
test.bat
```
Or directly via `javac` + `TestRunner`:
```powershell
javac -d bin -cp "src/main/resources;src/main/java;src/test/java" (Get-ChildItem -Path src/main/java,src/test/java -Filter *.java -Recurse | ForEach-Object { $_.FullName })
java -cp "bin;src/main/resources" com.qveto.exam.TestRunner
```
Verified **77 / 77** automated tests passing across **9 test suites** (`PasswordUtilTest`, `InputValidatorTest`, `ModelTest`, `DAOTest`, `AuthServiceTest`, `ExamServiceTest`, `TimedExamWorkflowTest`, `FrontendUITest`, `ResultReportingTest`), including window resize bounds, rapid-click & double-submission concurrency guards, anti-leak answer protection, empty-state placeholders, and disconnected MySQL fallback workflows.
