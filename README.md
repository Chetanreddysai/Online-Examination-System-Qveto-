# Qveto-Java-Team-Project-02: Online Examination System (Project 3)

[![Java Version](https://img.shields.io/badge/Java-17%20%2F%2021-orange.svg)](https://adoptium.net/)
[![Build Tool](https://img.shields.io/badge/Build-Maven%20%2F%20Batch-blue.svg)](https://maven.apache.org/)
[![Database](https://img.shields.io/badge/Database-MySQL%208.x-lightgrey.svg)](https://www.mysql.com/)
[![UI Framework](https://img.shields.io/badge/UI-Java%20Swing%20(CardLayout)-green.svg)](https://docs.oracle.com/en/java/javase/21/docs/api/java.desktop/javax/swing/package-summary.html)

A desktop-based **Online Examination System** built with **Java Swing** and **MySQL** that enables administrators to configure exams, manage reusable question banks, analyze multi-filtered candidate performance, and export CSV reports—while candidates take timed multiple-choice assessments featuring live countdown timers, interactive question palettes, continuous autosave, confirmed manual submission, automatic timeout lockdown, and post-submission scorecard reviews.

---

## 📌 Project Overview

Developed as **Project 3 (Online Examination System)** under the **Qveto Technologies Java Development Internship** following the 4-week implementation lifecycle:
- **Week 1:** Requirements, Database Schema, `CardLayout` Application Shell, SHA-256 Auth & Input Validation
- **Week 2:** Admin Exam Authoring, Reusable Question Bank, Pre-Exam Syllabus & Student Portal Catalog
- **Week 3:** Timed Assessment Engine (`javax.swing.Timer`), Interactive Question Palette, Autosave, ACID Persistence & Dual Submission Controls
- **Week 4:** Results Scorecard, Anti-Leak Question Review, Attempt History Breakdown, Multi-Filter Score Analytics, CSV Export, UI Polish & Edge-Case Hardening

> For complete Swing architecture diagrams, component specifications, and design tokens, see [FRONTEND_ARCHITECTURE.md](FRONTEND_ARCHITECTURE.md) and [MEMBER1_FRONTEND_TASK_SHEET.md](MEMBER1_FRONTEND_TASK_SHEET.md).

---

## 🏗️ Architecture & Packages

```text
src/main/java/com/qveto/exam/
├── Main.java                       # Application bootstrap (Swing EventQueue EDT)
├── model/                          # Domain entities and enums
│   ├── User.java                   # User entity (Admin / Student)
│   ├── Role.java                   # Role enum (ADMIN, STUDENT)
│   ├── Exam.java                   # Examination configuration entity
│   ├── Question.java               # MCQ entity with 4 options, answer key, and marks
│   ├── ExamAttempt.java            # Student assessment attempt lifecycle entity
│   ├── AttemptStatus.java          # IN_PROGRESS, SUBMITTED, TIMED_OUT, ABANDONED
│   ├── SubmissionType.java         # MANUAL, AUTO_TIMEOUT
│   ├── AttemptAnswer.java          # Persisted candidate option per question
│   └── ExamResult.java             # Computed score, percentage, accuracy, and pass/fail
├── dao/                            # JDBC persistence layer (PreparedStatements & ACID transactions)
│   ├── UserDAO.java                # User queries & authentication
│   ├── ExamDAO.java                # Exam catalog & status updates
│   ├── QuestionDAO.java            # Reusable question bank CRUD & exam mapping
│   ├── AttemptDAO.java             # Dynamic answer upsert, palette sync & transactional finalization
│   └── ResultDAO.java              # Score calculation, persistence, and reporting queries
├── service/                        # Business logic, grading rules & offline demo fallback
│   ├── AuthService.java            # Authentication, registration & profile security
│   └── ExamService.java            # Catalogs, attempt lifecycle, grading & CSV export
├── validation/                     # Input validation layer
│   ├── InputValidator.java         # Email regex, password rules, exam/MCQ constraints
│   └── ValidationResult.java       # Structured field error collector
├── util/                           # Shared infrastructure helpers
│   ├── DBConnection.java           # Externalized JDBC loader with connectivity diagnostics
│   ├── PasswordUtil.java           # SHA-256 password hashing & verification
│   ├── SessionManager.java         # Thread-safe active session store
│   └── AppConstants.java           # Theme colors, fonts, and CardLayout IDs
└── ui/                             # Presentation layer (Java Swing — Member 1)
    ├── MainFrame.java              # Root JFrame with CardLayout router & window-close guard
    ├── UIStyleHelper.java          # RoundedBorder, Zebra/Badge renderers & Empty-State wrappers
    ├── LoginPanel.java             # Sign-in card with DB status badge & demo quick-fill buttons
    ├── RegisterPanel.java          # Student registration form with validation hints
    ├── AdminDashboardPanel.java    # Admin exams, question bank, multi-filter analytics & CSV export
    ├── StudentDashboardPanel.java  # Candidate portal, searchable catalog & assessment history
    ├── CreateExamDialog.java       # Exam creation modal
    ├── AddQuestionDialog.java      # Reusable MCQ authoring modal
    ├── UserProfileDialog.java      # Profile details & password update modal
    ├── ExamDetailsDialog.java      # Pre-exam syllabus & proctoring guidelines modal
    ├── TimedExamPanel.java         # Timed exam engine, countdown, palette, shortcuts & autosave
    ├── ExamResultPanel.java        # Result scorecard, KPIs, review filters & key protection
    └── AttemptReviewDialog.java    # Historical attempt breakdown & question rationale inspector
```

---

## 🔑 Default Synthetic Credentials

| Role | Email | Password | Notes |
| :--- | :--- | :--- | :--- |
| **System Admin** | `admin@qveto.com` | `Admin@123` | Full access to exam creation, question bank & analytics |
| **Student 1** | `student1@qveto.com` | `Student@123` | Registered candidate (Aarav Patel) |
| **Student 2** | `student2@qveto.com` | `Student@123` | Registered candidate (Diya Sharma) |

*(One-click quick-fill buttons are included on the login screen for testing.)*

---

## 🗄️ Database Setup (MySQL)

1. Ensure MySQL Server (`8.x`) is running on port `3306`.
2. Initialize the database schema:
   ```bash
   mysql -u root -p < database/schema.sql
   ```
3. Load synthetic seed data:
   ```bash
   mysql -u root -p < database/seed.sql
   ```
4. Verify or customize credentials in `src/main/resources/db.properties`:
   ```properties
   db.url=jdbc:mysql://localhost:3306/online_exam_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
   db.user=root
   db.password=root
   ```

> **Offline / Standalone Mode:** If MySQL is unreachable, `AuthService` and `ExamService` automatically fall back to seeded in-memory data so every frontend screen, exam workflow, scorecard, and CSV export runs seamlessly without JDBC crashes.

---

## 🚀 Running the Application

### Option A: Windows Batch Launcher
```cmd
run.bat
```

### Option B: Maven
```bash
mvn clean compile exec:java
```

---

## 🧪 Running Automated Unit & UI Tests

Run the zero-dependency standalone test runner covering **77 automated tests across 9 suites**:

### Option A: Windows Test Script
```cmd
test.bat
```

### Option B: Compile & Execute `TestRunner`
```powershell
javac -d bin -cp "src/main/resources;src/main/java;src/test/java" (Get-ChildItem -Path src/main/java,src/test/java -Filter *.java -Recurse | ForEach-Object { $_.FullName })
java -cp "bin;src/main/resources" com.qveto.exam.TestRunner
```

### Option C: Maven
```bash
mvn test
```

---

## 👥 Team & Ownership

- **Member 1 (Frontend & UI/UX Engineer):** `Chetanreddysai` (`chetanreddysai@gmail.com`) — Swing Presentation Layer (`com.qveto.exam.ui`), `AppConstants`, `FrontendUITest`
- **Member 2 (Backend & Database Engineer):** `Hack44` (Harsh Verma) — Domain Models, JDBC DAOs, Services, SQL Schema & Backend Tests
- **Project:** Qveto Java Development Internship — Project 3
