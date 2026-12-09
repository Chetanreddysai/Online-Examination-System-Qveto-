package com.qveto.exam;

import com.qveto.exam.model.*;
import com.qveto.exam.service.AuthService;
import com.qveto.exam.service.ExamService;
import com.qveto.exam.ui.AdminDashboardPanel;
import com.qveto.exam.ui.AttemptReviewDialog;
import com.qveto.exam.ui.ExamResultPanel;
import com.qveto.exam.ui.LoginPanel;
import com.qveto.exam.ui.MainFrame;
import com.qveto.exam.ui.RegisterPanel;
import com.qveto.exam.ui.StudentDashboardPanel;
import com.qveto.exam.ui.TimedExamPanel;
import com.qveto.exam.ui.UIStyleHelper;
import com.qveto.exam.ui.UserProfileDialog;
import com.qveto.exam.util.AppConstants;
import com.qveto.exam.util.DBConnection;
import com.qveto.exam.util.SessionManager;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.*;

/**
 * Automated UI and Presentation Layer Unit Tests for Member 1 (Frontend Engineer).
 * Verifies Swing CardLayout routing, question palette states, answer persistence,
 * keyboard accessibility, and real-time catalog filtering.
 */
public class FrontendUITest {

    public void testMainFrameInitialization() {
        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            Assert.assertNotNull(frame, "MainFrame should instantiate cleanly");
            Assert.assertTrue(frame.getWidth() >= 860, "Frame width should satisfy minimum constraints");
            Assert.assertTrue(frame.getHeight() >= 580, "Frame height should satisfy minimum constraints");
            frame.dispose();
        });
    }

    public void testStudentDashboardCatalogFilter() {
        AuthService authService = new AuthService();
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();

        StudentDashboardPanel dashboard = new StudentDashboardPanel(frame, authService, examService);
        dashboard.refreshData();

        int initialCount = dashboard.getExamsTable().getRowCount();
        Assert.assertTrue(initialCount > 0, "Catalog should display available exams initially");

        // Filter by 'Java'
        dashboard.getExamSearchField().setText("Java");
        dashboard.filterExamsTable();
        int filteredCount = dashboard.getExamsTable().getRowCount();
        Assert.assertTrue(filteredCount > 0, "Filter for 'Java' should return matching exams");
        Assert.assertTrue(filteredCount <= initialCount, "Filtered count should be less than or equal to total");

        // Filter by non-existent keyword
        dashboard.getExamSearchField().setText("NonExistentTopicXYZ");
        dashboard.filterExamsTable();
        Assert.assertEquals(0, dashboard.getExamsTable().getRowCount(), "Non-matching search should clear table rows");

        // Reset filter
        dashboard.getExamSearchField().setText("");
        dashboard.filterExamsTable();
        Assert.assertEquals(initialCount, dashboard.getExamsTable().getRowCount(), "Clearing search should restore all rows");

        frame.dispose();
    }

    public void testTimedExamFlagForReview() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);

        Assert.assertEquals(0, panel.getFlaggedQuestions().size(), "Flagged questions should initially be empty");

        // Toggle flag on question 1
        panel.toggleFlagCurrentQuestion();
        Assert.assertEquals(1, panel.getFlaggedQuestions().size(), "Question 1 should now be flagged");
        Assert.assertTrue(panel.isQuestionFlagged(1), "Question 1 should report flagged state as true");

        // Toggle flag again (unflag)
        panel.toggleFlagCurrentQuestion();
        Assert.assertEquals(0, panel.getFlaggedQuestions().size(), "Unflagging should remove question from review set");
        Assert.assertFalse(panel.isQuestionFlagged(1), "Question 1 should no longer report flagged state");

        frame.dispose();
    }

    public void testTimedExamAnswerSelectionAndOptionPersistence() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);

        // Select Option 'B' for first question
        panel.selectOption("B");
        Assert.assertEquals("B", panel.getSelectedAnswers().get(1), "Selected option B should be recorded");

        // Switch to Option 'C'
        panel.selectOption("C");
        Assert.assertEquals("C", panel.getSelectedAnswers().get(1), "Changing option to C should update recorded answer");

        frame.dispose();
    }

    public void testExamResultScorecardCalculations() {
        MainFrame frame = new MainFrame();
        ExamResultPanel resultPanel = new ExamResultPanel(frame);
        Exam sampleExam = new Exam(1, "Java Exam", "Desc", 15, 5, 50.0, 50.0, true);

        // Passed attempt: 40/50 = 80% (>= 50% passing threshold)
        ExamResult passResult = new ExamResult(1, 1, 2, 1, 5, 5, 4, 1, 40.0, 50.0, 80.0, true, null);
        passResult.setExamTitle("Java Exam");
        resultPanel.displayResult(passResult, sampleExam, new ArrayList<>(), new HashMap<>());
        Assert.assertTrue(passResult.isPassed(), "Result with 80% should be graded as PASSED");

        // Failed attempt: 20/50 = 40% (< 50% passing threshold)
        ExamResult failResult = new ExamResult(2, 2, 2, 1, 5, 5, 2, 3, 20.0, 50.0, 40.0, false, null);
        failResult.setExamTitle("Java Exam");
        resultPanel.displayResult(failResult, sampleExam, new ArrayList<>(), new HashMap<>());
        Assert.assertFalse(failResult.isPassed(), "Result with 40% should be graded as FAILED");

        frame.dispose();
    }

    public void testProgressBarUpdates() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);

        Assert.assertNotNull(panel.getExamProgressBar(), "Progress bar should be instantiated");
        Assert.assertEquals(0, panel.getExamProgressBar().getValue(), "Progress bar should start at 0%");

        // Answer question 1 (1 out of 5 = 20%)
        panel.selectOption("A");
        Assert.assertEquals(20, panel.getExamProgressBar().getValue(), "1 answered out of 5 should equal 20%");

        frame.dispose();
    }

    public void testExamActiveStateAndAbandonment() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Assert.assertFalse(panel.isExamActive(), "Exam should not be active before start");

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);
        Assert.assertTrue(panel.isExamActive(), "Exam should be marked active once started");

        // Abandon session
        panel.abandonActiveSession();
        Assert.assertFalse(panel.isExamActive(), "Exam should no longer be active after abandonment");

        frame.dispose();
    }

    public void testCountdownTimerWarningThresholds() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);

        // 1. Initial Normal State (900s > 300s)
        Assert.assertEquals(900, panel.getRemainingSeconds(), "Initial duration should be 900 seconds");
        Assert.assertEquals(new java.awt.Color(30, 58, 138), panel.getTimerBadgeLabel().getBackground(), "Normal timer background should be navy");
        Assert.assertFalse(panel.isWarned5Min(), "5-min warning should not be flagged initially");

        // 2. Warning State (<= 300s)
        panel.setRemainingSeconds(250);
        Assert.assertEquals(AppConstants.COLOR_WARNING, panel.getTimerBadgeLabel().getBackground(), "Timer background at 250s should be amber warning");
        Assert.assertTrue(panel.isWarned5Min(), "5-min warning flag should be true");

        // 3. Urgent State (<= 60s)
        panel.setRemainingSeconds(55);
        Assert.assertEquals(AppConstants.COLOR_DANGER, panel.getTimerBadgeLabel().getBackground(), "Timer background at 55s should be red alert");
        Assert.assertTrue(panel.isWarned1Min(), "1-min warning flag should be true");

        // 4. Critical Pulse State (<= 30s)
        panel.setRemainingSeconds(28);
        Assert.assertEquals(AppConstants.COLOR_DANGER, panel.getTimerBadgeLabel().getBackground(), "Even second <= 30s should be danger red");
        panel.setRemainingSeconds(27);
        Assert.assertEquals(new java.awt.Color(153, 27, 27), panel.getTimerBadgeLabel().getBackground(), "Odd second <= 30s should be dark crimson pulse");

        panel.abandonActiveSession();
        frame.dispose();
    }

    public void testQuestionPaletteNavigationAndFilters() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);

        // 1. Initial palette state check
        Assert.assertEquals(0, panel.getAnsweredCount(), "Initially 0 questions should be answered");
        Assert.assertEquals(0, panel.getFlaggedCount(), "Initially 0 questions should be flagged");
        Assert.assertEquals(5, panel.getUnansweredCount(), "Initially 5 questions should be unanswered");
        Assert.assertNotNull(panel.getPaletteSummaryLabel(), "Palette summary label should not be null");
        Assert.assertTrue(panel.getPaletteSummaryLabel().getText().contains("0/5 Ans"), "Summary should state 0/5 Ans");
        Assert.assertEquals(5, panel.getPaletteButtons().size(), "There should be 5 palette buttons");
        Assert.assertEquals("1", panel.getPaletteButtons().get(0).getText(), "First button should start with label 1");

        // 2. Answer Q1 (Index 0)
        panel.selectOption("B");
        Assert.assertEquals(1, panel.getAnsweredCount(), "Answered count should now be 1");
        Assert.assertEquals(4, panel.getUnansweredCount(), "Unanswered count should now be 4");
        Assert.assertEquals("✓1", panel.getPaletteButtons().get(0).getText(), "Answered button 1 should have checkmark prefix");
        Assert.assertTrue(panel.getPaletteButtons().get(0).getToolTipText().contains("Answered (Option B)"), "Tooltip should indicate Answered Option B");

        // 3. Navigate to Q2 (Index 1) and Flag it
        panel.navigateQuestion(1);
        panel.toggleFlagCurrentQuestion();
        Assert.assertEquals(1, panel.getFlaggedCount(), "Flagged count should now be 1");
        Assert.assertEquals("⚑2", panel.getPaletteButtons().get(1).getText(), "Flagged unanswered button 2 should have flag symbol");
        Assert.assertTrue(panel.getPaletteButtons().get(1).getToolTipText().contains("[FLAGGED FOR REVIEW]"), "Tooltip should note flagged for review");

        // 4. Navigate to Q3 (Index 2), Answer & Flag it
        panel.navigateQuestion(2);
        panel.selectOption("C");
        panel.toggleFlagCurrentQuestion();
        Assert.assertEquals(2, panel.getAnsweredCount(), "Answered count should be 2");
        Assert.assertEquals(2, panel.getFlaggedCount(), "Flagged count should be 2");
        Assert.assertEquals("★3", panel.getPaletteButtons().get(2).getText(), "Answered and flagged button 3 should display star icon");

        // 5. Test Quick-Jump algorithms
        // Currently at index 2. Next unanswered should be index 3 (Q4).
        Assert.assertEquals(3, panel.findNextUnansweredIndex(), "Next unanswered after Q3 should be Q4 (index 3)");
        panel.jumpToNextUnanswered();
        Assert.assertEquals(3, panel.getCurrentIndex(), "Should have navigated to index 3");

        // Answer Q4 and Q5
        panel.selectOption("D");
        panel.navigateQuestion(4);
        panel.selectOption("A");

        // Current answers: Q1, Q3, Q4, Q5. Unanswered is only Q2 (index 1).
        // Since we are at index 4, jumping to next unanswered should wrap around to index 1.
        Assert.assertEquals(1, panel.findNextUnansweredIndex(), "Next unanswered should wrap to index 1 (Q2)");
        panel.jumpToNextUnanswered();
        Assert.assertEquals(1, panel.getCurrentIndex(), "Should have wrapped around to index 1");

        // Answer Q2
        panel.selectOption("A");
        Assert.assertEquals(5, panel.getAnsweredCount(), "All 5 questions should now be answered");
        Assert.assertEquals(-1, panel.findNextUnansweredIndex(), "When all answered, findNextUnansweredIndex should return -1");

        // Test Next Flagged jump: flagged questions are Q2 (index 1) and Q3 (index 2).
        // From index 1, next flagged is index 2.
        Assert.assertEquals(2, panel.findNextFlaggedIndex(), "Next flagged from index 1 should be index 2");
        panel.jumpToNextFlagged();
        Assert.assertEquals(2, panel.getCurrentIndex(), "Jumped to index 2");

        // From index 2, next flagged should wrap around to index 1.
        Assert.assertEquals(1, panel.findNextFlaggedIndex(), "Next flagged from index 2 should wrap around to index 1");
        panel.jumpToNextFlagged();
        Assert.assertEquals(1, panel.getCurrentIndex(), "Jumped back to index 1");

        panel.abandonActiveSession();
        frame.dispose();
    }

    public void testContinuousAnswerPersistenceAcrossNavigation() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);

        int attemptId = panel.getCurrentAttempt().getAttemptId();

        // Initially on Q1 (index 0). No option selected yet.
        Assert.assertNotNull(panel.getAutosaveBadgeLabel(), "Autosave badge label should exist");
        Assert.assertTrue(panel.getAutosaveBadgeLabel().getText().contains("Cleared")
                || panel.getAutosaveBadgeLabel().getText().contains("Not Answered"),
                "Initial autosave badge should indicate no answer");

        // 1. Select Option "B" on Q1 (Question ID 1)
        panel.selectOption("B");
        Assert.assertEquals("B", panel.getSelectedAnswers().get(1), "Selected answer for Q1 should be B");
        Assert.assertEquals("● Saved", panel.getAutosaveBadgeLabel().getText(), "Autosave badge should say Saved");
        Assert.assertEquals("B", examService.getAnswersForAttempt(attemptId).get(1), "Persistence store should reflect answer B");

        // 2. Navigate forward to Q2 (index 1)
        panel.navigateQuestion(1);
        Assert.assertEquals(1, panel.getCurrentIndex(), "Should now be on index 1");
        Assert.assertTrue(panel.getAutosaveBadgeLabel().getText().contains("Cleared")
                || panel.getAutosaveBadgeLabel().getText().contains("Not Answered"),
                "Q2 should not be answered yet");

        // 3. Select Option "D" on Q2 (Question ID 2)
        panel.selectOption("D");
        Assert.assertEquals("D", panel.getSelectedAnswers().get(2), "Selected answer for Q2 should be D");
        Assert.assertEquals("● Saved", panel.getAutosaveBadgeLabel().getText(), "Autosave badge on Q2 should say Saved");

        // 4. Jump via palette to Q4 (index 3, Question ID 4)
        panel.navigateQuestion(3);
        panel.selectOption("A");
        Assert.assertEquals("A", panel.getSelectedAnswers().get(4), "Selected answer for Q4 should be A");

        // 5. Navigate BACK to Q1 (index 0) - test answer restoration
        panel.navigateQuestion(0);
        Assert.assertEquals("B", panel.getSelectedAnswers().get(1), "Q1 selection must persist across navigation");
        Assert.assertEquals("● Saved", panel.getAutosaveBadgeLabel().getText(), "Autosave badge should show Saved on return to Q1");

        // 6. Test Clear Answer on Q1
        panel.clearSelectedAnswer();
        Assert.assertNull(panel.getSelectedAnswers().get(1), "Answer for Q1 should be removed from selectedAnswers");
        Assert.assertEquals("○ Cleared", panel.getAutosaveBadgeLabel().getText(), "Autosave badge should show Cleared");
        Assert.assertNull(examService.getAnswersForAttempt(attemptId).get(1), "Persistence store should clear answer for Q1");

        // 7. Navigate away and back to verify cleared state remains intact
        panel.navigateQuestion(1);
        Assert.assertEquals("D", panel.getSelectedAnswers().get(2), "Q2 answer D must still be intact");
        panel.navigateQuestion(0);
        Assert.assertNull(panel.getSelectedAnswers().get(1), "Q1 must still remain cleared after navigating away and back");

        panel.abandonActiveSession();
        frame.dispose();
    }

    public void testSessionRecoveryAndBulkAnswerRestoration() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);

        // Pre-create an attempt session and persist answers for Q1 ("C") and Q3 ("A")
        com.qveto.exam.model.ExamAttempt restoredAttempt = examService.startAttempt(1, 1);
        examService.recordAnswer(restoredAttempt.getAttemptId(), 1, "C");
        examService.recordAnswer(restoredAttempt.getAttemptId(), 3, "A");

        // Launch assessment with existing attempt
        panel.startAssessment(sampleExam, restoredAttempt);

        // Verify restored session state
        Assert.assertEquals(2, panel.getAnsweredCount(), "Restored session should have 2 answered questions");
        Assert.assertEquals("C", panel.getSelectedAnswers().get(1), "Q1 should be restored with answer C");
        Assert.assertEquals("A", panel.getSelectedAnswers().get(3), "Q3 should be restored with answer A");
        Assert.assertEquals("✓1", panel.getPaletteButtons().get(0).getText(), "Palette button 1 should have checkmark");
        Assert.assertEquals("✓3", panel.getPaletteButtons().get(2).getText(), "Palette button 3 should have checkmark");
        Assert.assertEquals(40, panel.getExamProgressBar().getValue(), "Progress bar should show 40% (2/5)");
        Assert.assertTrue(panel.getPaletteSummaryLabel().getText().contains("2/5 Ans"), "Summary should show 2/5 Ans");

        // On initial Q1 load, autosave badge should indicate Saved
        Assert.assertEquals("● Saved", panel.getAutosaveBadgeLabel().getText(), "Autosave badge should reflect restored saved choice");

        panel.abandonActiveSession();
        frame.dispose();
    }

    public void testSubmissionControlsAndTimeoutLockdown() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);

        // 1. Initial State before submission
        Assert.assertFalse(panel.isSubmissionLocked(), "Assessment must start in unlocked state");
        Assert.assertTrue(panel.isExamActive(), "Assessment must be active initially");
        Assert.assertTrue(panel.getOptionARadio().isEnabled(), "Radio options must be enabled initially");
        Assert.assertTrue(panel.getSubmitBtn().isEnabled(), "Submit button must be enabled initially");
        Assert.assertTrue(panel.getPaletteButtons().get(0).isEnabled(), "Palette buttons must be enabled initially");

        // 2. Select Option on Q1 (index 0) and flag Q2 (index 1)
        panel.selectOption("B");
        panel.navigateQuestion(1);
        panel.toggleFlagCurrentQuestion();
        Assert.assertEquals("B", panel.getSelectedAnswers().get(1), "Q1 should have choice B");
        Assert.assertTrue(panel.isQuestionFlagged(2), "Q2 should be flagged");

        // 3. Trigger Auto-Timeout Submission Lockdown
        panel.handleAutoTimeoutSubmission(false);

        // 4. Verify Immediate Lockdown
        Assert.assertTrue(panel.isSubmissionLocked(), "Assessment must be locked after auto-timeout");
        Assert.assertFalse(panel.isExamActive(), "Assessment must no longer be active");
        Assert.assertEquals(SubmissionType.AUTO_TIMEOUT, panel.getLastSubmissionType(), "Submission type should be AUTO_TIMEOUT");
        Assert.assertNotNull(panel.getLastGradedResult(), "Graded exam result must be produced");
        Assert.assertEquals(1, panel.getLastGradedResult().getAnsweredCount(), "Result should record 1 answered question");

        // Verify all interactive UI controls are disabled
        Assert.assertFalse(panel.getOptionARadio().isEnabled(), "Option A radio must be disabled upon lockdown");
        Assert.assertFalse(panel.getOptionBRadio().isEnabled(), "Option B radio must be disabled upon lockdown");
        Assert.assertFalse(panel.getOptionCRadio().isEnabled(), "Option C radio must be disabled upon lockdown");
        Assert.assertFalse(panel.getOptionDRadio().isEnabled(), "Option D radio must be disabled upon lockdown");
        Assert.assertFalse(panel.getSubmitBtn().isEnabled(), "Submit button must be disabled upon lockdown");
        Assert.assertFalse(panel.getPrevBtn().isEnabled(), "Previous button must be disabled upon lockdown");
        Assert.assertFalse(panel.getNextBtn().isEnabled(), "Next button must be disabled upon lockdown");
        Assert.assertFalse(panel.getClearBtn().isEnabled(), "Clear button must be disabled upon lockdown");
        Assert.assertFalse(panel.getFlagBtn().isEnabled(), "Flag button must be disabled upon lockdown");
        Assert.assertFalse(panel.getJumpUnansweredBtn().isEnabled(), "Jump unanswered button must be disabled upon lockdown");
        Assert.assertFalse(panel.getJumpFlaggedBtn().isEnabled(), "Jump flagged button must be disabled upon lockdown");

        for (JButton palBtn : panel.getPaletteButtons()) {
            Assert.assertFalse(palBtn.isEnabled(), "Palette button must be disabled upon lockdown");
        }

        // Verify timer and autosave visual indicators
        Assert.assertTrue(panel.getTimerBadgeLabel().getText().contains("00:00"), "Timer badge should indicate 00:00 expiry");
        Assert.assertTrue(panel.getAutosaveBadgeLabel().getText().contains("Locked"), "Autosave badge should indicate Locked");

        // 5. Verify Tamper-Proofing (no post-submission mutations allowed)
        panel.selectOption("C");
        Assert.assertFalse("C".equals(panel.getSelectedAnswers().get(2)), "Option selection after lock must be rejected");

        panel.clearSelectedAnswer();
        Assert.assertEquals("B", panel.getSelectedAnswers().get(1), "Clearing answer after lock must be rejected");

        panel.toggleFlagCurrentQuestion();
        Assert.assertTrue(panel.isQuestionFlagged(2), "Toggling flag after lock must be rejected");

        int curIdx = panel.getCurrentIndex();
        panel.navigateQuestion(3);
        Assert.assertEquals(curIdx, panel.getCurrentIndex(), "Navigation after lock must be rejected");

        frame.dispose();
    }

    public void testManualSubmissionControlsAndReLockPrevention() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        Exam sampleExam = new Exam(1, "Test Assessment", "Desc", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);

        // Answer Q1 with "C" (which is correct)
        panel.selectOption("C");

        // Submit via manual submission
        panel.submitAssessment(SubmissionType.MANUAL);

        Assert.assertTrue(panel.isSubmissionLocked(), "Assessment should be locked after manual submission");
        Assert.assertEquals(SubmissionType.MANUAL, panel.getLastSubmissionType(), "Last submission type should be MANUAL");
        Assert.assertNotNull(panel.getLastGradedResult(), "Graded exam result should be generated");
        Assert.assertEquals(1, panel.getLastGradedResult().getAnsweredCount(), "1 question answered");
        Assert.assertTrue(panel.getAutosaveBadgeLabel().getText().contains("Submitted"), "Autosave badge should show Submitted");

        // Test Unlock / New Session reset
        panel.unlockAllControls();
        Assert.assertFalse(panel.isSubmissionLocked(), "Controls should be unlocked after unlockAllControls");
        Assert.assertTrue(panel.getSubmitBtn().isEnabled(), "Submit button should be re-enabled");

        frame.dispose();
    }

    public void testExamResultScorecardUIDeckAndOutcomeBanners() {
        MainFrame frame = new MainFrame();
        ExamResultPanel resultPanel = new ExamResultPanel(frame);
        Exam sampleExam = new Exam(1, "Fullstack Java Certification", "Comprehensive evaluation", 60, 3, 30.0, 50.0, true);

        List<Question> questions = new ArrayList<>();
        questions.add(new Question(101, "Java", "Which collection is synchronized?", "ArrayList", "Vector", "LinkedList", "HashSet", "B", 10.0));
        questions.add(new Question(102, "Java", "What is default value of boolean?", "true", "false", "null", "0", "B", 10.0));
        questions.add(new Question(103, "Java", "Which keyword prevents inheritance?", "static", "abstract", "final", "const", "C", 10.0));

        // 1. Test PASSED Scorecard Scenario (20/30 = 66.7% >= 50%)
        Map<Integer, String> passedAnswers = new HashMap<>();
        passedAnswers.put(101, "B"); // Correct (+10)
        passedAnswers.put(102, "A"); // Incorrect (0)
        // 103 is skipped (0)
        ExamResult passResult = new ExamResult(10, 501, 2, 1, 3, 2, 1, 1, 10.0, 30.0, 66.7, true, new java.sql.Timestamp(System.currentTimeMillis()));
        passResult.setScore(20.0);
        passResult.setPercentage(66.7);
        passResult.setPassed(true);

        resultPanel.displayResult(passResult, sampleExam, questions, passedAnswers);

        Assert.assertNotNull(resultPanel.getStatusBannerLabel(), "Status banner should exist");
        Assert.assertTrue(resultPanel.getStatusBannerLabel().getText().contains("PASSED"), "Status banner must celebrate PASSED");
        Assert.assertEquals("PASSED", resultPanel.getOutcomeBadgeLabel().getText(), "Outcome badge should state PASSED");
        Assert.assertEquals(new java.awt.Color(16, 185, 129), resultPanel.getOutcomeBadgeLabel().getForeground(), "Outcome badge should be green");
        Assert.assertTrue(resultPanel.getScoreMetricLabel().getText().contains("20.0"), "Score metric should display 20.0");
        Assert.assertTrue(resultPanel.getPercentageMetricLabel().getText().contains("66.7%"), "Percentage metric should display 66.7%");
        Assert.assertEquals(67, resultPanel.getPerformanceProgressBar().getValue(), "Progress bar should round to 67%");
        Assert.assertTrue(resultPanel.getCandidateMetaLabel().getText().contains("Attempt #501"), "Candidate meta bar must include attempt ID");

        // Verify Review Table outcomes (Correct, Incorrect, Skipped)
        Assert.assertEquals(3, resultPanel.getReviewTableModel().getRowCount(), "Table must have 3 question rows");
        Assert.assertEquals("✔ Correct", resultPanel.getReviewTableModel().getValueAt(0, 4), "Q1 should be graded as Correct");
        Assert.assertEquals("✘ Incorrect", resultPanel.getReviewTableModel().getValueAt(1, 4), "Q2 should be graded as Incorrect");
        Assert.assertEquals("○ Skipped", resultPanel.getReviewTableModel().getValueAt(2, 4), "Q3 should be graded as Skipped");

        // 2. Test FAILED Scorecard Scenario (0/30 = 0% < 50%)
        ExamResult failResult = new ExamResult(11, 502, 2, 1, 3, 1, 0, 1, 0.0, 30.0, 0.0, false, new java.sql.Timestamp(System.currentTimeMillis()));
        resultPanel.displayResult(failResult, sampleExam, questions, new HashMap<>());

        Assert.assertTrue(resultPanel.getStatusBannerLabel().getText().contains("NOT MET"), "Status banner must indicate criteria NOT MET");
        Assert.assertEquals("FAILED", resultPanel.getOutcomeBadgeLabel().getText(), "Outcome badge should state FAILED");
        Assert.assertEquals(AppConstants.COLOR_DANGER, resultPanel.getOutcomeBadgeLabel().getForeground(), "Outcome badge should be red");
        Assert.assertEquals(0, resultPanel.getPerformanceProgressBar().getValue(), "Progress bar should show 0%");

        // 3. Test references preservation
        Assert.assertEquals(failResult, resultPanel.getLastResult(), "Last result reference must be stored");
        Assert.assertEquals(sampleExam, resultPanel.getLastExam(), "Last exam reference must be stored");

        frame.dispose();
    }

    public void testQuestionReviewTableOutcomeFiltering() {
        MainFrame frame = new MainFrame();
        ExamResultPanel resultPanel = new ExamResultPanel(frame);
        Exam sampleExam = new Exam(1, "Advanced Java & Streams", "Evaluation", 45, 4, 40.0, 50.0, true);

        List<Question> questions = new ArrayList<>();
        questions.add(new Question(201, "Java", "Which interface does List implement?", "Collection", "Map", "Set", "Queue", "A", 10.0));
        questions.add(new Question(202, "Java", "Which method starts a thread?", "run()", "start()", "init()", "execute()", "B", 10.0));
        questions.add(new Question(203, "Java", "What is size of char in Java?", "8-bit", "16-bit", "32-bit", "64-bit", "B", 10.0));
        questions.add(new Question(204, "Java", "Is String immutable in Java?", "No", "Yes", "Depends", "None", "B", 10.0));

        Map<Integer, String> selected = new HashMap<>();
        selected.put(201, "A"); // Correct (+10)
        selected.put(202, "A"); // Incorrect (User 'A', Key 'B')
        // 203 skipped
        selected.put(204, "B"); // Correct (+10)

        ExamResult result = new ExamResult(15, 601, 2, 1, 4, 3, 2, 1, 20.0, 40.0, 50.0, true, new java.sql.Timestamp(System.currentTimeMillis()));
        resultPanel.displayResult(result, sampleExam, questions, selected);

        // 1. Initial State: All 4 rows displayed
        Assert.assertEquals(4, resultPanel.getReviewTableModel().getRowCount(), "Initial review table should contain all 4 questions");
        Assert.assertTrue(resultPanel.getFilterStatusLabel().getText().contains("4 of 4"), "Status label should report 4 of 4 questions");

        // 2. Filter: Correct Only
        resultPanel.getFilterComboBox().setSelectedIndex(1);
        Assert.assertEquals(2, resultPanel.getReviewTableModel().getRowCount(), "Filter 'Correct Only' should display exactly 2 rows");
        Assert.assertEquals("✔ Correct", resultPanel.getReviewTableModel().getValueAt(0, 4), "Filtered row 1 outcome should be Correct");
        Assert.assertEquals("✔ Correct", resultPanel.getReviewTableModel().getValueAt(1, 4), "Filtered row 2 outcome should be Correct");

        // 3. Filter: Incorrect Only
        resultPanel.getFilterComboBox().setSelectedIndex(2);
        Assert.assertEquals(1, resultPanel.getReviewTableModel().getRowCount(), "Filter 'Incorrect Only' should display exactly 1 row");
        Assert.assertEquals("✘ Incorrect", resultPanel.getReviewTableModel().getValueAt(0, 4), "Filtered row outcome should be Incorrect");
        Assert.assertTrue(resultPanel.getReviewTableModel().getValueAt(0, 1).toString().contains("starts a thread"), "Row should be Question 202");

        // 4. Filter: Skipped Only
        resultPanel.getFilterComboBox().setSelectedIndex(3);
        Assert.assertEquals(1, resultPanel.getReviewTableModel().getRowCount(), "Filter 'Skipped Only' should display exactly 1 row");
        Assert.assertEquals("○ Skipped", resultPanel.getReviewTableModel().getValueAt(0, 4), "Filtered row outcome should be Skipped");
        Assert.assertTrue(resultPanel.getReviewTableModel().getValueAt(0, 1).toString().contains("size of char"), "Row should be Question 203");

        // 5. Keyword search filter
        resultPanel.getFilterComboBox().setSelectedIndex(0); // Reset to All
        Assert.assertEquals(4, resultPanel.getReviewTableModel().getRowCount(), "Reset to All should display 4 rows");

        resultPanel.getSearchField().setText("immutable");
        Assert.assertEquals(1, resultPanel.getReviewTableModel().getRowCount(), "Search 'immutable' should return 1 matching question");
        Assert.assertTrue(resultPanel.getReviewTableModel().getValueAt(0, 1).toString().contains("String immutable"), "Should find Question 204");

        resultPanel.getSearchField().setText("nonExistentKeyword123");
        Assert.assertEquals(0, resultPanel.getReviewTableModel().getRowCount(), "Search non-existent should clear all rows");

        resultPanel.getSearchField().setText("");
        Assert.assertEquals(4, resultPanel.getReviewTableModel().getRowCount(), "Clearing search field should restore all 4 questions");

        frame.dispose();
    }

    public void testAnswerKeyProtectionAndAntiLeakSafeguards() {
        MainFrame frame = new MainFrame();
        ExamResultPanel resultPanel = new ExamResultPanel(frame);
        Exam sampleExam = new Exam(1, "Secure Assessment", "Evaluation", 30, 2, 20.0, 50.0, true);

        List<Question> questions = new ArrayList<>();
        questions.add(new Question(301, "Security", "What does TLS provide?", "Confidentiality", "Noise", "Lag", "None", "A", 10.0));
        questions.add(new Question(302, "Security", "Which is a hashing algorithm?", "AES", "SHA-256", "RSA", "DES", "B", 10.0));

        Map<Integer, String> selected = new HashMap<>();
        selected.put(301, "A"); // Correct
        selected.put(302, "C"); // Incorrect

        ExamResult result = new ExamResult(16, 701, 2, 1, 2, 2, 1, 1, 10.0, 20.0, 50.0, true, new java.sql.Timestamp(System.currentTimeMillis()));

        // 1. Test Protected Mode (allowAnswerKeyReveal = false)
        resultPanel.displayResult(result, sampleExam, questions, selected, false);

        Assert.assertFalse(resultPanel.isAnswerKeysRevealed(), "Answer keys should be marked protected");
        Assert.assertTrue(resultPanel.getSecurityBadgeLabel().getText().contains("Protected"), "Security badge should warn Answer Keys Protected");

        // Correct answer column must be masked as Protected (Hidden) - NEVER leak "Option A" or "Option B"
        String col3Row0 = resultPanel.getReviewTableModel().getValueAt(0, 3).toString();
        String col3Row1 = resultPanel.getReviewTableModel().getValueAt(1, 3).toString();
        Assert.assertTrue(col3Row0.contains("Protected"), "Correct answer column must mask key in Row 0");
        Assert.assertTrue(col3Row1.contains("Protected"), "Correct answer column must mask key in Row 1");
        Assert.assertFalse(col3Row0.contains("Option A"), "Column 3 MUST NOT leak 'Option A' when protected");
        Assert.assertFalse(col3Row1.contains("Option B"), "Column 3 MUST NOT leak 'Option B' when protected");

        // Inspection details text must safeguard the key
        String inspectDetails = resultPanel.getQuestionInspectionDetails(0);
        Assert.assertTrue(inspectDetails.contains("Protected"), "Inspection text must state answer key is protected");
        Assert.assertFalse(inspectDetails.contains("Correct Answer: Option A"), "Inspection text MUST NOT leak authoritative key when sealed");

        // 2. Test Unsealed Mode (allowAnswerKeyReveal = true)
        resultPanel.setAnswerKeysRevealed(true);
        Assert.assertTrue(resultPanel.isAnswerKeysRevealed(), "Answer keys should now be unsealed");
        Assert.assertTrue(resultPanel.getSecurityBadgeLabel().getText().contains("Released"), "Security badge should state Answer Keys Released");

        String unsealedCol3Row0 = resultPanel.getReviewTableModel().getValueAt(0, 3).toString();
        String unsealedCol3Row1 = resultPanel.getReviewTableModel().getValueAt(1, 3).toString();
        Assert.assertEquals("Option A", unsealedCol3Row0, "Unsealed row 0 should display Option A");
        Assert.assertEquals("Option B", unsealedCol3Row1, "Unsealed row 1 should display Option B");

        String unsealedInspect = resultPanel.getQuestionInspectionDetails(0);
        Assert.assertTrue(unsealedInspect.contains("Option A"), "Unsealed inspection should now present Option A");
        Assert.assertTrue(unsealedInspect.contains("Accurate!"), "Unsealed rationale should provide pedagogical reinforcement");

        frame.dispose();
    }

    public void testCandidateAssessmentHistoryFiltering() {
        AuthService authService = new AuthService();
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();

        User student = new User(2, "Alice Student", "alice@qveto.com", Role.STUDENT, "9876543210");
        SessionManager.setCurrentUser(student);

        StudentDashboardPanel dashboard = new StudentDashboardPanel(frame, authService, examService);
        dashboard.refreshData();

        JTable histTable = dashboard.getHistoryTable();
        Assert.assertNotNull(histTable, "History table should be instantiated");
        int totalAttempts = dashboard.getCurrentStudentHistory().size();

        // If mock/DB returns history attempts
        if (totalAttempts > 0) {
            Assert.assertEquals(totalAttempts, histTable.getRowCount(), "History table should display all candidate attempts");

            // Filter by Passed
            dashboard.getHistoryFilterComboBox().setSelectedIndex(1);
            dashboard.filterHistoryTable();
            for (int r = 0; r < histTable.getRowCount(); r++) {
                String outcome = histTable.getValueAt(r, 5).toString();
                Assert.assertTrue(outcome.contains("PASSED"), "Outcome must be PASSED in filtered view");
            }

            // Filter by Failed
            dashboard.getHistoryFilterComboBox().setSelectedIndex(2);
            dashboard.filterHistoryTable();
            for (int r = 0; r < histTable.getRowCount(); r++) {
                String outcome = histTable.getValueAt(r, 5).toString();
                Assert.assertTrue(outcome.contains("FAILED"), "Outcome must be FAILED in filtered view");
            }

            // Reset Filter
            dashboard.getHistoryFilterComboBox().setSelectedIndex(0);
            dashboard.filterHistoryTable();
            Assert.assertEquals(totalAttempts, histTable.getRowCount(), "Resetting filter should restore all attempts");

            // Search by non-existent query
            dashboard.getHistorySearchField().setText("NonExistentAssessmentTitle999");
            Assert.assertEquals(0, histTable.getRowCount(), "Non-existent search query should yield 0 rows");

            // Clear search
            dashboard.getHistorySearchField().setText("");
            Assert.assertEquals(totalAttempts, histTable.getRowCount(), "Clearing search restores all rows");
        }

        frame.dispose();
    }

    public void testAttemptReviewDialogBreakdownAndFiltering() {
        ExamResult result = new ExamResult(50, 801, 2, 1, 3, 2, 1, 1, 10.0, 30.0, 33.3, false, new java.sql.Timestamp(System.currentTimeMillis()));
        result.setExamTitle("Mock Core Java Assessment");
        result.setStudentName("Alice Student");

        List<Question> questions = new ArrayList<>();
        questions.add(new Question(401, "Java", "Which collection is synchronized?", "ArrayList", "Vector", "LinkedList", "HashSet", "B", 10.0));
        questions.add(new Question(402, "Java", "What is default value of boolean?", "true", "false", "null", "0", "B", 10.0));
        questions.add(new Question(403, "Java", "Which keyword prevents inheritance?", "static", "abstract", "final", "const", "C", 10.0));

        Map<Integer, String> answers = new HashMap<>();
        answers.put(401, "B"); // Correct (+10)
        answers.put(402, "A"); // Incorrect (User 'A', Key 'B')
        // 403 skipped

        AttemptReviewDialog dialog = new AttemptReviewDialog((Frame) null, result, questions, answers);

        // 1. Initial State: All 3 questions
        Assert.assertEquals(3, dialog.getTableModel().getRowCount(), "Dialog table should contain all 3 questions");
        Assert.assertEquals("✔ Correct", dialog.getTableModel().getValueAt(0, 4), "Q1 should be graded as Correct");
        Assert.assertEquals("✘ Incorrect", dialog.getTableModel().getValueAt(1, 4), "Q2 should be graded as Incorrect");
        Assert.assertEquals("○ Skipped", dialog.getTableModel().getValueAt(2, 4), "Q3 should be graded as Skipped");
        Assert.assertEquals(33, dialog.getProgressBar().getValue(), "Progress bar should show 33%");

        // 2. Filter: Correct Only
        dialog.getFilterComboBox().setSelectedIndex(1);
        Assert.assertEquals(1, dialog.getTableModel().getRowCount(), "Filter Correct Only should show 1 row");
        Assert.assertEquals("✔ Correct", dialog.getTableModel().getValueAt(0, 4), "Outcome must be Correct");
        Assert.assertTrue(dialog.getTableModel().getValueAt(0, 1).toString().contains("synchronized"), "Row should be Q401");

        // 3. Filter: Incorrect Only
        dialog.getFilterComboBox().setSelectedIndex(2);
        Assert.assertEquals(1, dialog.getTableModel().getRowCount(), "Filter Incorrect Only should show 1 row");
        Assert.assertEquals("✘ Incorrect", dialog.getTableModel().getValueAt(0, 4), "Outcome must be Incorrect");
        Assert.assertTrue(dialog.getTableModel().getValueAt(0, 1).toString().contains("boolean"), "Row should be Q402");

        // 4. Filter: Skipped Only
        dialog.getFilterComboBox().setSelectedIndex(3);
        Assert.assertEquals(1, dialog.getTableModel().getRowCount(), "Filter Skipped Only should show 1 row");
        Assert.assertEquals("○ Skipped", dialog.getTableModel().getValueAt(0, 4), "Outcome must be Skipped");
        Assert.assertTrue(dialog.getTableModel().getValueAt(0, 1).toString().contains("inheritance"), "Row should be Q403");

        // 5. Keyword search filter
        dialog.getFilterComboBox().setSelectedIndex(0); // Reset to All
        Assert.assertEquals(3, dialog.getTableModel().getRowCount(), "Reset to All should display 3 rows");

        dialog.getSearchField().setText("boolean");
        Assert.assertEquals(1, dialog.getTableModel().getRowCount(), "Search 'boolean' should return 1 row");

        dialog.getSearchField().setText("");
        Assert.assertEquals(3, dialog.getTableModel().getRowCount(), "Clearing search restores 3 rows");

        // 6. Detailed question inspection text
        String inspectDetails = dialog.getQuestionInspectionDetails(0);
        Assert.assertTrue(inspectDetails.contains("Candidate Selection: Option B"), "Inspection must show Candidate Choice B");
        Assert.assertTrue(inspectDetails.contains("Correct Answer: Option B"), "Inspection must show Correct Choice B");
        Assert.assertTrue(inspectDetails.contains("Accurate!"), "Inspection must include pedagogical rationale");

        dialog.dispose();
    }

    public void testAdminDashboardMultiFilterScoreAnalytics() {
        AuthService authService = new AuthService();
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        AdminDashboardPanel adminPanel = new AdminDashboardPanel(frame, authService, examService);

        List<ExamResult> dataset = new ArrayList<>();
        ExamResult r1 = new ExamResult(101, 1, 2, 1, 5, 5, 5, 0, 50.0, 50.0, 100.0, true, new java.sql.Timestamp(System.currentTimeMillis()));
        r1.setExamTitle("Java Core & Swing Fundamentals");
        r1.setStudentName("Aarav Patel");

        ExamResult r2 = new ExamResult(102, 2, 3, 1, 5, 5, 3, 2, 30.0, 50.0, 60.0, true, new java.sql.Timestamp(System.currentTimeMillis()));
        r2.setExamTitle("Java Core & Swing Fundamentals");
        r2.setStudentName("Diya Sharma");

        ExamResult r3 = new ExamResult(103, 3, 4, 2, 5, 5, 1, 4, 10.0, 50.0, 20.0, false, new java.sql.Timestamp(System.currentTimeMillis()));
        r3.setExamTitle("Database Management Systems & SQL");
        r3.setStudentName("Rohan Verma");

        ExamResult r4 = new ExamResult(104, 4, 5, 2, 5, 5, 4, 1, 40.0, 50.0, 80.0, true, new java.sql.Timestamp(System.currentTimeMillis()));
        r4.setExamTitle("Database Management Systems & SQL");
        r4.setStudentName("Meera Iyer");

        dataset.add(r1);
        dataset.add(r2);
        dataset.add(r3);
        dataset.add(r4);

        adminPanel.setCandidateResultsForDisplay(dataset);

        // 1. All 4 submissions shown initially
        Assert.assertEquals(4, adminPanel.getResultsTableModel().getRowCount(), "Initial analytics table must display all 4 submissions");
        Assert.assertEquals("4 Submissions", adminPanel.getFilteredCountLabel().getText(), "Filtered count label should show 4 Submissions");
        Assert.assertEquals("65.0%", adminPanel.getAvgPercentageLabel().getText(), "Mean percentage across 100, 60, 20, 80 should be 65.0%");
        Assert.assertEquals("75.0%", adminPanel.getFilteredPassRateLabel().getText(), "Pass rate (3/4) should be 75.0%");
        Assert.assertEquals("50.0 / 50.0", adminPanel.getHighestScoreLabel().getText(), "Highest score should be 50.0 / 50.0");

        // 2. Filter by Exam Title
        adminPanel.getExamFilterCombo().setSelectedItem("Database Management Systems & SQL");
        Assert.assertEquals(2, adminPanel.getResultsTableModel().getRowCount(), "Exam filter should narrow down to 2 DBMS submissions");
        Assert.assertEquals("50.0%", adminPanel.getFilteredPassRateLabel().getText(), "DBMS subset pass rate (1/2) should be 50.0%");

        // 3. Combined Filter: Exam + Outcome = Passed Only
        adminPanel.getOutcomeFilterCombo().setSelectedIndex(1); // Passed Only
        Assert.assertEquals(1, adminPanel.getResultsTableModel().getRowCount(), "Combined Exam + Passed should yield 1 row (Meera Iyer)");
        Assert.assertEquals("Meera Iyer", adminPanel.getResultsTableModel().getValueAt(0, 1), "Filtered candidate must be Meera Iyer");

        // 4. Reset filters & test Score Bracket filter (Distinction 80%+)
        adminPanel.resetResultFilters();
        Assert.assertEquals(4, adminPanel.getResultsTableModel().getRowCount(), "Resetting filters must restore all 4 rows");

        adminPanel.getScoreRangeCombo().setSelectedIndex(1); // Distinction (80%+)
        Assert.assertEquals(2, adminPanel.getResultsTableModel().getRowCount(), "Distinction bracket must match 100% (Aarav) and 80% (Meera)");
        Assert.assertEquals("90.0%", adminPanel.getAvgPercentageLabel().getText(), "Distinction mean percentage should be 90.0%");

        // 5. Score Bracket: Needs Attention (<50%)
        adminPanel.getScoreRangeCombo().setSelectedIndex(3);
        Assert.assertEquals(1, adminPanel.getResultsTableModel().getRowCount(), "Needs Attention bracket must match 20% (Rohan)");
        Assert.assertEquals("Rohan Verma", adminPanel.getResultsTableModel().getValueAt(0, 1), "Candidate must be Rohan Verma");

        // 6. Keyword search filter
        adminPanel.resetResultFilters();
        adminPanel.getCandidateSearchField().setText("diya");
        Assert.assertEquals(1, adminPanel.getResultsTableModel().getRowCount(), "Search 'diya' should return 1 row");
        Assert.assertEquals("Diya Sharma", adminPanel.getResultsTableModel().getValueAt(0, 1), "Candidate must be Diya Sharma");

        frame.dispose();
    }

    public void testAdminDashboardCSVExportTrigger() throws Exception {
        AuthService authService = new AuthService();
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        AdminDashboardPanel adminPanel = new AdminDashboardPanel(frame, authService, examService);

        Assert.assertNotNull(adminPanel.getExportBtn(), "CSV Export trigger button must be initialized");
        Assert.assertTrue(adminPanel.getExportBtn().getText().contains("CSV"), "Export button label must mention CSV");

        List<ExamResult> dataset = new ArrayList<>();
        ExamResult r1 = new ExamResult(201, 1, 2, 1, 5, 5, 5, 0, 50.0, 50.0, 100.0, true, new java.sql.Timestamp(System.currentTimeMillis()));
        r1.setExamTitle("Java Core & Swing Fundamentals");
        r1.setStudentName("Aarav Patel");

        ExamResult r2 = new ExamResult(202, 2, 3, 2, 5, 5, 1, 4, 10.0, 50.0, 20.0, false, new java.sql.Timestamp(System.currentTimeMillis()));
        r2.setExamTitle("Database Management Systems & SQL");
        r2.setStudentName("Rohan Verma");

        dataset.add(r1);
        dataset.add(r2);
        adminPanel.setCandidateResultsForDisplay(dataset);

        // Apply Passed Only filter so only Aarav Patel is in filtered dataset
        adminPanel.getOutcomeFilterCombo().setSelectedIndex(1);
        Assert.assertEquals(1, adminPanel.getFilteredCandidateResults().size(), "Only 1 passed result should remain filtered");

        File tempFile = File.createTempFile("admin_filtered_export", ".csv");
        tempFile.deleteOnExit();

        boolean exported = adminPanel.exportFilteredResultsToCSV(tempFile);
        Assert.assertTrue(exported, "CSV export of filtered analytics must succeed");
        Assert.assertTrue(tempFile.exists() && tempFile.length() > 0, "Exported CSV file must be written and non-empty");

        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new FileReader(tempFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }

        Assert.assertEquals(2, lines.size(), "CSV should contain 1 header row + 1 filtered candidate row");
        Assert.assertTrue(lines.get(0).contains("Candidate Name"), "CSV header must contain Candidate Name");
        Assert.assertTrue(lines.get(1).contains("Aarav Patel"), "CSV data row must contain filtered candidate Aarav Patel");

        frame.dispose();
    }

    public void testUIStyleHelperRoundedBordersAndRenderers() {
        // 1. RoundedBorder radius and insets verification
        UIStyleHelper.RoundedBorder border = new UIStyleHelper.RoundedBorder(AppConstants.COLOR_PRIMARY, 14, 2);
        Assert.assertEquals(14, border.getRadius(), "RoundedBorder should preserve configured radius");
        Assert.assertEquals(AppConstants.COLOR_PRIMARY, border.getBorderColor(), "RoundedBorder should preserve border color");
        Assert.assertTrue(border.getBorderInsets(new JPanel()).top >= 2, "Insets should reflect border padding");

        // 2. Modern table styling + Zebra striping renderer
        DefaultTableModel model = new DefaultTableModel(new Object[]{"ID", "Outcome"}, 0);
        model.addRow(new Object[]{1, "✔ PASSED"});
        model.addRow(new Object[]{2, "✘ FAILED"});
        model.addRow(new Object[]{3, "🔒 Protected"});

        JTable table = new JTable(model);
        UIStyleHelper.applyModernTableStyling(table);
        Assert.assertTrue(table.getRowHeight() >= 32, "Modern table styling should set comfortable 32px+ row height");
        Assert.assertFalse(table.getShowVerticalLines(), "Vertical grid lines should be hidden for clean UI");

        UIStyleHelper.ZebraTableCellRenderer zebra = new UIStyleHelper.ZebraTableCellRenderer(JLabel.CENTER);
        Component evenRow = zebra.getTableCellRendererComponent(table, "1", false, false, 0, 0);
        Color evenBg = evenRow.getBackground();
        Component oddRow = zebra.getTableCellRendererComponent(table, "2", false, false, 1, 0);
        Color oddBg = oddRow.getBackground();
        Assert.assertEquals(Color.WHITE, evenBg, "Even row background must be crisp white");
        Assert.assertEquals(new Color(249, 250, 251), oddBg, "Odd row background must apply subtle zebra tint");

        // 3. Semantic StatusBadgeCellRenderer colors
        UIStyleHelper.StatusBadgeCellRenderer badgeRenderer = new UIStyleHelper.StatusBadgeCellRenderer();
        Color passFg = badgeRenderer.getTableCellRendererComponent(table, "✔ PASSED", false, false, 0, 1).getForeground();
        Color failFg = badgeRenderer.getTableCellRendererComponent(table, "✘ FAILED", false, false, 1, 1).getForeground();
        Color lockFg = badgeRenderer.getTableCellRendererComponent(table, "🔒 Protected", false, false, 2, 1).getForeground();

        Assert.assertEquals(new Color(5, 150, 105), passFg, "PASSED status must render green");
        Assert.assertEquals(new Color(220, 38, 38), failFg, "FAILED status must render crimson red");
        Assert.assertEquals(new Color(180, 83, 9), lockFg, "Protected status must render amber");
    }

    public void testEmptyStatePlaceholdersOnZeroRowFilters() {
        AuthService authService = new AuthService();
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();

        // 1. StudentDashboardPanel available exams empty-state switching
        StudentDashboardPanel studentPanel = new StudentDashboardPanel(frame, authService, examService);
        studentPanel.refreshData();
        Assert.assertFalse(studentPanel.getExamsTableContainer().isShowingEmptyState(), "Non-empty catalog must show table");

        studentPanel.getExamSearchField().setText("NoSuchExamMatchingXYZ");
        studentPanel.filterExamsTable();
        Assert.assertTrue(studentPanel.getExamsTableContainer().isShowingEmptyState(), "Zero matching exams must show empty placeholder");

        studentPanel.getExamSearchField().setText("");
        studentPanel.filterExamsTable();
        Assert.assertFalse(studentPanel.getExamsTableContainer().isShowingEmptyState(), "Clearing search must restore exam table");

        // 2. AdminDashboardPanel results empty-state switching
        AdminDashboardPanel adminPanel = new AdminDashboardPanel(frame, authService, examService);
        adminPanel.refreshData();
        Assert.assertFalse(adminPanel.getResultsTableContainer().isShowingEmptyState(), "Seeded admin results must display table");

        adminPanel.getCandidateSearchField().setText("NonExistentCandidateXYZ99");
        Assert.assertTrue(adminPanel.getResultsTableContainer().isShowingEmptyState(), "Zero matching submissions must display empty placeholder");

        adminPanel.resetResultFilters();
        Assert.assertFalse(adminPanel.getResultsTableContainer().isShowingEmptyState(), "Resetting filters must restore candidate results table");

        // 3. ExamResultPanel & AttemptReviewDialog empty-state switching
        ExamResultPanel resultPanel = new ExamResultPanel(frame);
        Assert.assertTrue(resultPanel.getReviewTableContainer().isShowingEmptyState(), "Uninitialized result panel should show empty placeholder");

        Exam sampleExam = new Exam(1, "Polish Check", "Desc", 30, 1, 10.0, 50.0, true);
        List<Question> qs = Collections.singletonList(new Question(501, "UI", "Is Swing EDT single-threaded?", "Yes", "No", "Maybe", "None", "A", 10.0));
        ExamResult res = new ExamResult(99, 999, 2, 1, 1, 1, 1, 0, 10.0, 10.0, 100.0, true, new java.sql.Timestamp(System.currentTimeMillis()));
        Map<Integer, String> ans = Collections.singletonMap(501, "A");

        resultPanel.displayResult(res, sampleExam, qs, ans);
        Assert.assertFalse(resultPanel.getReviewTableContainer().isShowingEmptyState(), "Populated result panel must show review table");

        resultPanel.getSearchField().setText("NoMatchingKeyword");
        Assert.assertTrue(resultPanel.getReviewTableContainer().isShowingEmptyState(), "Zero matching questions must toggle empty placeholder");

        AttemptReviewDialog dialog = new AttemptReviewDialog((Frame) null, res, qs, ans);
        Assert.assertFalse(dialog.getReviewTableContainer().isShowingEmptyState(), "Populated review dialog must show table");
        dialog.getSearchField().setText("NoMatchingKeyword");
        Assert.assertTrue(dialog.getReviewTableContainer().isShowingEmptyState(), "Zero matching dialog rows must show empty placeholder");

        dialog.dispose();
        frame.dispose();
    }

    public void testWindowResizingAndMinimumConstraints() {
        MainFrame frame = new MainFrame();
        Dimension minSize = frame.getMinimumSize();
        Assert.assertNotNull(minSize, "MainFrame must enforce a minimum size");
        Assert.assertEquals(860, minSize.width, "Minimum width must be 860px");
        Assert.assertEquals(580, minSize.height, "Minimum height must be 580px");

        // Test resizing down to minimum boundary and scaling up to widescreen
        frame.setSize(860, 580);
        frame.validate();
        Assert.assertEquals(860, frame.getWidth(), "Frame should resize cleanly to 860px minimum width");
        Assert.assertEquals(580, frame.getHeight(), "Frame should resize cleanly to 580px minimum height");

        frame.setSize(1600, 960);
        frame.validate();
        Assert.assertEquals(1600, frame.getWidth(), "Frame should expand cleanly to 1600px widescreen");
        Assert.assertEquals(960, frame.getHeight(), "Frame should expand cleanly to 960px height");

        // Test card navigation across all screens and null/blank safety
        frame.showCard(null);
        frame.showCard("");
        frame.showCard(AppConstants.CARD_REGISTER);
        frame.showCard(AppConstants.CARD_STUDENT_DASHBOARD);
        frame.showCard(AppConstants.CARD_ADMIN_DASHBOARD);
        frame.showCard(AppConstants.CARD_LOGIN);

        Assert.assertTrue(frame.getContentPane().getComponentCount() > 0, "Root CardLayout container must remain attached after resize and card cycling");
        frame.dispose();
    }

    public void testRapidClicksAndDoubleSubmissionConcurrency() {
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        TimedExamPanel panel = new TimedExamPanel(frame, examService);

        User student = new User(2, "Aarav Patel", "aarav@qveto.com", Role.STUDENT, "9876543210");
        SessionManager.setCurrentUser(student);

        Exam sampleExam = new Exam(1, "Java Core & Swing Fundamentals", "Concurrency Check", 15, 5, 50.0, 50.0, true);
        panel.startAssessment(sampleExam);

        // 1. Rapid out-of-bounds navigation clicks should be ignored safely
        panel.navigateQuestion(-5);
        panel.navigateQuestion(-1);
        Assert.assertEquals(0, panel.getCurrentIndex(), "Negative out-of-bounds navigation must not crash or corrupt currentIndex");

        // 2. Rapid option switching and invalid option keys
        panel.selectOption("A");
        panel.selectOption("B");
        panel.selectOption("C");
        panel.selectOption("INVALID_KEY");
        panel.selectOption(null);
        panel.selectOption(" b ");
        Assert.assertEquals("B", panel.getSelectedAnswers().get(1), "Normalized rapid option selection should settle cleanly on B without storing invalid keys");

        // 3. Rapid repeated flag toggles
        for (int i = 0; i < 5; i++) {
            panel.toggleFlagCurrentQuestion();
        }
        Assert.assertTrue(panel.isQuestionFlagged(1), "Odd number of rapid flag toggles (5) should leave question flagged");

        // 4. Negative timer clamping check
        panel.setRemainingSeconds(-12);
        Assert.assertTrue(panel.getTimerBadgeLabel().getText().contains("00:00"), "Negative remaining seconds must clamp display to 00:00");

        // 5. Double-submission concurrency guard (Manual followed immediately by Auto-Timeout)
        panel.submitAssessment(SubmissionType.MANUAL);
        ExamResult firstResult = panel.getLastGradedResult();
        Assert.assertTrue(panel.isSubmissionLocked(), "First submission must lock controls immediately");
        Assert.assertEquals(SubmissionType.MANUAL, panel.getLastSubmissionType(), "First submission type must be MANUAL");
        Assert.assertNotNull(firstResult, "First submission must generate a graded result");

        // Subsequent rapid duplicate trigger must be ignored cleanly
        panel.submitAssessment(SubmissionType.AUTO_TIMEOUT);
        panel.handleAutoTimeoutSubmission(false);
        Assert.assertEquals(SubmissionType.MANUAL, panel.getLastSubmissionType(), "Duplicate auto-timeout trigger must NOT overwrite locked MANUAL submission");
        Assert.assertEquals(firstResult, panel.getLastGradedResult(), "Duplicate submit trigger must NOT re-grade attempt");

        // Post-submission tampering attempts must be blocked
        panel.selectOption("D");
        panel.clearSelectedAnswer();
        panel.navigateQuestion(2);
        Assert.assertEquals("B", panel.getSelectedAnswers().get(1), "Locked exam must reject post-submission option modifications");
        Assert.assertEquals(0, panel.getCurrentIndex(), "Locked exam must reject post-submission question navigation");

        frame.dispose();
    }

    public void testNetworkDisconnectResilienceAndFallback() throws Exception {
        // Simulate offline / disconnected MySQL environment using fallback repositories
        boolean dbOnline = DBConnection.isDatabaseConnected();
        Assert.assertFalse(dbOnline, "Local test harness operates in offline/disconnected database mode");

        AuthService authService = new AuthService();
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();

        // 1. Offline Login fallback should continue operating cleanly without uncaught SQL exceptions
        User loggedIn = authService.login("student@qveto.com", "student123");
        if (loggedIn != null) {
            SessionManager.setCurrentUser(loggedIn);
        }

        // 2. Student Dashboard refresh in disconnected mode must populate seeded mock exams cleanly
        StudentDashboardPanel studentDashboard = new StudentDashboardPanel(frame, authService, examService);
        studentDashboard.refreshData();
        Assert.assertTrue(studentDashboard.getExamsTable().getRowCount() > 0, "Offline fallback must still load available examinations");

        // 3. Timed Exam start, answer persistence, and grading under network disconnect
        TimedExamPanel timedPanel = new TimedExamPanel(frame, examService);
        Exam firstExam = studentDashboard.getCachedAvailableExams().get(0);
        timedPanel.startAssessment(firstExam);
        Assert.assertTrue(timedPanel.isExamActive(), "Timed exam session must start smoothly in offline mode");
        timedPanel.selectOption("C");
        timedPanel.submitAssessment(SubmissionType.MANUAL);
        Assert.assertNotNull(timedPanel.getLastGradedResult(), "Offline submission fallback must compute graded ExamResult");

        // 4. Admin Dashboard analytics and CSV export under network disconnect
        AdminDashboardPanel adminDashboard = new AdminDashboardPanel(frame, authService, examService);
        adminDashboard.refreshData();
        Assert.assertTrue(adminDashboard.getResultsTableModel().getRowCount() > 0, "Admin analytics must load fallback candidate results offline");

        File offlineCsv = File.createTempFile("offline_resilience_export", ".csv");
        offlineCsv.deleteOnExit();
        Assert.assertTrue(adminDashboard.exportFilteredResultsToCSV(offlineCsv), "CSV export must function independently of database connectivity");

        frame.dispose();
    }

    public void testAllButtonsHaveVisibleHighContrastStyling() throws Exception {
        LookAndFeel originalLaf = UIManager.getLookAndFeel();
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        try {
            MainFrame frame = new MainFrame();
            List<JButton> allButtons = new ArrayList<>();
            collectButtons(frame.getContentPane(), allButtons);

            Assert.assertTrue(allButtons.size() >= 15, "Application screens should expose all interactive action buttons");

            for (JButton btn : allButtons) {
                Color fg = btn.getForeground();
                Color bg = btn.getBackground();
                Assert.assertNotNull(fg, "Button '" + btn.getText() + "' foreground must not be null");
                Assert.assertNotNull(bg, "Button '" + btn.getText() + "' background must not be null");

                // Link-style buttons use transparent content area; every other visible button uses ModernButtonUI
                if (btn.isContentAreaFilled() || btn.getUI() instanceof UIStyleHelper.ModernButtonUI) {
                    Assert.assertTrue(btn.getUI() instanceof UIStyleHelper.ModernButtonUI,
                            "Styled button '" + btn.getText() + "' must use UIStyleHelper.ModernButtonUI to resist Windows LAF white-out");
                    Assert.assertFalse(fg.equals(bg), "Button '" + btn.getText() + "' foreground and background must contrast");

                    if (Color.WHITE.equals(fg)) {
                        double bgLuminance = (0.299 * bg.getRed() + 0.587 * bg.getGreen() + 0.114 * bg.getBlue());
                        Assert.assertTrue(bgLuminance < 180.0,
                                "White-text button '" + btn.getText() + "' must have a dark high-contrast fill background");

                        // Offscreen render pixel check under System LookAndFeel
                        btn.setSize(180, 40);
                        BufferedImage img = new BufferedImage(180, 40, BufferedImage.TYPE_INT_ARGB);
                        Graphics2D g2 = img.createGraphics();
                        g2.setColor(Color.WHITE);
                        g2.fillRect(0, 0, 180, 40);
                        btn.paint(g2);
                        g2.dispose();
                        int cornerInsidePixel = img.getRGB(4, 4);
                        Assert.assertTrue((cornerInsidePixel & 0x00FFFFFF) != 0x00FFFFFF,
                                "Rendered button '" + btn.getText() + "' fill must NOT wash out to white under Windows LookAndFeel");
                    }
                }
            }
            frame.dispose();
        } finally {
            if (originalLaf != null) {
                try {
                    UIManager.setLookAndFeel(originalLaf);
                } catch (Exception ignored) {}
            }
        }
    }

    private void collectButtons(Container root, List<JButton> out) {
        if (root == null) return;
        for (Component c : root.getComponents()) {
            if (c instanceof JComboBox || c instanceof JScrollBar) {
                continue; // Skip LookAndFeel-managed internal arrow buttons
            }
            if (c instanceof JButton) {
                out.add((JButton) c);
            } else if (c instanceof Container) {
                collectButtons((Container) c, out);
            }
        }
    }

    public void testLoginAndRegisterAlignmentAndPasswordToggle() {
        AuthService authService = new AuthService();
        MainFrame frame = new MainFrame();
        LoginPanel loginPanel = new LoginPanel(frame, authService);
        RegisterPanel registerPanel = new RegisterPanel(frame, authService);

        // 1. Verify field label groups share identical CENTER alignment (no half-shifted labels)
        JPanel emailGroup = (JPanel) loginPanel.getEmailLabel().getParent();
        JPanel passwordGroup = (JPanel) loginPanel.getPasswordLabel().getParent();
        Assert.assertEquals(Component.CENTER_ALIGNMENT, emailGroup.getAlignmentX(), "Email group must align along center axis");
        Assert.assertEquals(Component.CENTER_ALIGNMENT, passwordGroup.getAlignmentX(), "Password group must align along center axis");
        Assert.assertEquals(SwingConstants.LEFT, loginPanel.getEmailLabel().getHorizontalAlignment(), "Email label must be left-aligned within its group");
        Assert.assertEquals(SwingConstants.LEFT, loginPanel.getPasswordLabel().getHorizontalAlignment(), "Password label must be left-aligned within its group");

        // 2. Verify LoginPanel Show/Hide password toggle
        UIStyleHelper.PasswordToggleField loginToggle = loginPanel.getPasswordToggleField();
        Assert.assertFalse(loginToggle.isPasswordVisible(), "Password must be masked initially");
        Assert.assertTrue(loginPanel.getPasswordField().getEchoChar() != (char) 0, "Echo char must mask typed characters initially");
        Assert.assertEquals("Show", loginToggle.getToggleButton().getText(), "Toggle button should read 'Show' initially");

        loginToggle.getToggleButton().doClick();
        Assert.assertTrue(loginToggle.isPasswordVisible(), "Clicking Show must reveal password characters");
        Assert.assertEquals((char) 0, loginPanel.getPasswordField().getEchoChar(), "Echo char must be 0 when revealed");
        Assert.assertEquals("Hide", loginToggle.getToggleButton().getText(), "Toggle button should read 'Hide' when visible");

        // resetFields must clear inputs AND re-mask password
        loginPanel.resetFields();
        Assert.assertFalse(loginToggle.isPasswordVisible(), "resetFields() must re-mask password visibility");
        Assert.assertTrue(loginPanel.getPasswordField().getEchoChar() != (char) 0, "Echo char must be restored after reset");
        Assert.assertEquals("Show", loginToggle.getToggleButton().getText(), "Toggle text must reset to 'Show'");

        // 3. Verify RegisterPanel password toggle
        UIStyleHelper.PasswordToggleField regToggle = registerPanel.getPasswordToggleField();
        Assert.assertFalse(regToggle.isPasswordVisible(), "Register password must start masked");
        regToggle.getToggleButton().doClick();
        Assert.assertTrue(regToggle.isPasswordVisible(), "Clicking Show in RegisterPanel must reveal password");
        registerPanel.resetFields();
        Assert.assertFalse(regToggle.isPasswordVisible(), "RegisterPanel resetFields() must re-mask password");

        frame.dispose();
    }

    public void testAdminDashboardExamAndQuestionBankFilters() {
        AuthService authService = new AuthService();
        ExamService examService = new ExamService();
        MainFrame frame = new MainFrame();
        AdminDashboardPanel adminPanel = new AdminDashboardPanel(frame, authService, examService);
        adminPanel.refreshData();

        // 1. Examination Papers search & status filters
        int initialExams = adminPanel.getExamsTableModel().getRowCount();
        Assert.assertTrue(initialExams >= 2, "Seeded exams must appear in Admin Examination Papers table");

        adminPanel.getExamTitleSearchField().setText("Java");
        Assert.assertTrue(adminPanel.getExamsTableModel().getRowCount() >= 1, "Search 'Java' must match Java exam");
        Assert.assertTrue(adminPanel.getExamsTableModel().getRowCount() <= initialExams, "Filtered exam count must be <= total");

        adminPanel.getExamTitleSearchField().setText("NonExistentExamXYZ99");
        Assert.assertEquals(0, adminPanel.getExamsTableModel().getRowCount(), "Non-matching exam search should clear rows");
        Assert.assertTrue(adminPanel.getExamsTableContainer().isShowingEmptyState(), "Zero matching exams should display empty placeholder");

        adminPanel.getExamTitleSearchField().setText("");
        adminPanel.getExamStatusFilterCombo().setSelectedItem("Inactive");
        Assert.assertEquals(0, adminPanel.getExamsTableModel().getRowCount(), "Filtering Inactive when all exams are active yields 0 rows");

        adminPanel.getExamStatusFilterCombo().setSelectedItem("All Statuses");
        Assert.assertEquals(initialExams, adminPanel.getExamsTableModel().getRowCount(), "Resetting status filter restores all exams");
        Assert.assertFalse(adminPanel.getExamsTableContainer().isShowingEmptyState(), "Restored exams table hides empty placeholder");

        // 2. Question Bank subject & keyword filters
        int initialQuestions = adminPanel.getQuestionsTableModel().getRowCount();
        Assert.assertTrue(initialQuestions >= 10, "Seeded question bank should contain >= 10 questions");

        adminPanel.getQuestionSubjectFilterCombo().setSelectedItem("DBMS");
        int dbmsCount = adminPanel.getQuestionsTableModel().getRowCount();
        Assert.assertTrue(dbmsCount > 0 && dbmsCount < initialQuestions, "DBMS subject filter should isolate DBMS questions");
        for (int r = 0; r < dbmsCount; r++) {
            Assert.assertEquals("DBMS", adminPanel.getQuestionsTableModel().getValueAt(r, 1), "Filtered question row must belong to DBMS");
        }

        adminPanel.getQuestionSearchField().setText("ACID");
        Assert.assertEquals(1, adminPanel.getQuestionsTableModel().getRowCount(), "Combined DBMS + 'ACID' search should match 1 question");

        adminPanel.getQuestionSearchField().setText("NonExistentQuestionXYZ");
        Assert.assertEquals(0, adminPanel.getQuestionsTableModel().getRowCount(), "Non-existent keyword clears question table");
        Assert.assertTrue(adminPanel.getQuestionsTableContainer().isShowingEmptyState(), "Zero matching questions shows empty placeholder");

        adminPanel.getQuestionSubjectFilterCombo().setSelectedItem("All Subjects");
        adminPanel.getQuestionSearchField().setText("");
        Assert.assertEquals(initialQuestions, adminPanel.getQuestionsTableModel().getRowCount(), "Clearing filters restores all question bank entries");
        Assert.assertFalse(adminPanel.getQuestionsTableContainer().isShowingEmptyState(), "Restored question bank hides empty placeholder");

        frame.dispose();
    }

    public void testUserProfileDialogPasswordToggle() {
        AuthService authService = new AuthService();
        UserProfileDialog dialog = new UserProfileDialog(null, authService, null);

        UIStyleHelper.PasswordToggleField newPassToggle = dialog.getNewPassToggle();
        Assert.assertNotNull(newPassToggle, "UserProfileDialog must provide PasswordToggleField");
        Assert.assertFalse(newPassToggle.isPasswordVisible(), "Password field must start masked");
        Assert.assertTrue(newPassToggle.getToggleButton().getUI() instanceof UIStyleHelper.ModernButtonUI,
                "Password toggle button must use ModernButtonUI");

        newPassToggle.getToggleButton().doClick();
        Assert.assertTrue(newPassToggle.isPasswordVisible(), "Clicking toggle button must reveal password");
        Assert.assertEquals("Hide", newPassToggle.getToggleButton().getText(), "Toggle button must show 'Hide'");

        newPassToggle.getToggleButton().doClick();
        Assert.assertFalse(newPassToggle.isPasswordVisible(), "Second click must mask password again");
        Assert.assertEquals("Show", newPassToggle.getToggleButton().getText(), "Toggle button must show 'Show'");

        dialog.dispose();
    }
}
