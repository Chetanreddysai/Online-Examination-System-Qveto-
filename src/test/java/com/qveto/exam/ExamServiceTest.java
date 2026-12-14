package com.qveto.exam;

import com.qveto.exam.model.Exam;
import com.qveto.exam.model.Question;
import com.qveto.exam.model.Role;
import com.qveto.exam.model.User;
import com.qveto.exam.service.AuthService;
import com.qveto.exam.service.ExamService;
import com.qveto.exam.util.SessionManager;
import com.qveto.exam.validation.ValidationResult;

import java.util.List;

import static com.qveto.exam.Assert.*;

public class ExamServiceTest {

    private ExamService examService;
    private AuthService authService;

    public void setUp() {
        examService = new ExamService();
        authService = new AuthService();
        SessionManager.logout();
    }

    public void testCreateExamSuccess() {
        setUp();
        Exam exam = new Exam(0, "Data Structures Assessment", "Stacks, Queues, and Binary Trees", 45, 15, 100.0, 45.0, true);
        ValidationResult result = examService.createExam(exam);
        assertTrue(result.isValid(), "Exam creation with valid data should succeed");

        List<Exam> exams = examService.getAvailableExams();
        boolean found = false;
        for (Exam e : exams) {
            if ("Data Structures Assessment".equals(e.getTitle())) {
                found = true;
                break;
            }
        }
        assertTrue(found, "Newly created exam must appear in available exams");
    }

    public void testCreateExamValidationFailure() {
        setUp();
        Exam invalidExam = new Exam(0, "", "No title", -10, 0, -50.0, 120.0, true);
        ValidationResult result = examService.createExam(invalidExam);
        assertFalse(result.isValid(), "Exam creation with invalid fields should fail");
        assertTrue(result.getErrors().size() >= 3, "Multiple validation errors should be collected");
    }

    public void testAddQuestionToBank() {
        setUp();
        Question q = new Question(0, "Algorithms", "What is the time complexity of binary search on a sorted array?",
                "O(1)", "O(log n)", "O(n)", "O(n^2)", "B", 10.0);
        ValidationResult result = examService.addQuestionToBank(q, null);
        assertTrue(result.isValid(), "Adding valid question to bank should succeed");

        List<Question> bank = examService.getAllQuestionBank();
        boolean found = false;
        for (Question item : bank) {
            if (item.getQuestionText().contains("binary search")) {
                found = true;
                break;
            }
        }
        assertTrue(found, "Question must be present in the central question bank");
    }

    public void testAddQuestionValidationFailure() {
        setUp();
        Question invalidQ = new Question(0, "", "", "", "", "", "", "Z", -5.0);
        ValidationResult result = examService.addQuestionToBank(invalidQ, null);
        assertFalse(result.isValid(), "Invalid question must fail validation");
    }

    public void testToggleExamStatus() {
        setUp();
        List<Exam> exams = examService.getAvailableExams();
        assertFalse(exams.isEmpty(), "Available exams must not be empty");

        Exam first = exams.get(0);
        boolean initialStatus = first.isActive();

        boolean toggled = examService.toggleExamStatus(first.getExamId());
        assertTrue(toggled, "Toggle status must return true for valid exam id");
        assertEquals(!initialStatus, first.isActive(), "Exam active status should be inverted");

        // Toggle back to preserve state
        examService.toggleExamStatus(first.getExamId());
        assertEquals(initialStatus, first.isActive());
    }

    public void testUpdateProfileWorkflow() {
        setUp();
        User student = authService.login("student1@qveto.com", "Student@123");
        assertNotNull(student);

        ValidationResult res = authService.updateProfile(student.getUserId(), "Aarav P. Updated", "+91 99999 11111");
        assertTrue(res.isValid(), "Profile update should succeed");
        assertEquals("Aarav P. Updated", SessionManager.getCurrentUser().getFullName());
    }

    public void testUpdatePasswordWorkflow() {
        setUp();
        User student = authService.login("student2@qveto.com", "Student@123");
        assertNotNull(student);

        // Fail wrong old password
        ValidationResult failOld = authService.updatePassword(student.getUserId(), "WrongOldPass", "NewSecret@123", "NewSecret@123");
        assertFalse(failOld.isValid(), "Incorrect old password must fail");

        // Fail password mismatch
        ValidationResult failMismatch = authService.updatePassword(student.getUserId(), "Student@123", "NewSecret@123", "Mismatch@123");
        assertFalse(failMismatch.isValid(), "Password mismatch must fail");

        // Success password change
        ValidationResult success = authService.updatePassword(student.getUserId(), "Student@123", "NewSecret@123", "NewSecret@123");
        assertTrue(success.isValid(), "Valid password change must succeed");
    }

    public void testLinkExistingQuestionToExam() {
        setUp();
        Exam exam = new Exam(0, "Linked Bank Exam", "Exam linked from bank", 20, 1, 10.0, 50.0, true);
        assertTrue(examService.createExam(exam).isValid(), "Exam creation should succeed");

        Question standalone = new Question(0, "Security", "Which protocol encrypts HTTP traffic?",
                "FTP", "TLS/HTTPS", "Telnet", "SNMP", "B", 10.0);
        assertTrue(examService.addQuestionToBank(standalone, null).isValid(), "Standalone question creation should succeed");

        ValidationResult linked = examService.linkExistingQuestionToExam(exam.getExamId(), standalone.getQuestionId());
        assertTrue(linked.isValid(), "Linking existing question to exam should succeed");

        List<Question> mapped = examService.getQuestionsForExam(exam.getExamId());
        assertEquals(1, mapped.size(), "Mapped question count should be 1");
        assertEquals(standalone.getQuestionId(), mapped.get(0).getQuestionId(), "Linked question ID must match");

        ValidationResult duplicate = examService.linkExistingQuestionToExam(exam.getExamId(), standalone.getQuestionId());
        assertFalse(duplicate.isValid(), "Duplicate linking of same question should be rejected");

        ValidationResult unlinked = examService.unlinkQuestionFromExam(exam.getExamId(), standalone.getQuestionId());
        assertTrue(unlinked.isValid(), "Unlinking existing question should succeed");
        assertEquals(0, examService.getQuestionsForExam(exam.getExamId()).size(), "Exam should have 0 mapped questions after unlink");

        boolean stillInBank = false;
        for (Question q : examService.getAllQuestionBank()) {
            if (q.getQuestionId() == standalone.getQuestionId()) {
                stillInBank = true;
                break;
            }
        }
        assertTrue(stillInBank, "Unlinked question must remain preserved in reusable Question Bank");
    }

    public void testUpdateExamAndDeleteQuestion() {
        setUp();
        Exam exam = new Exam(0, "Original Exam Title", "Initial syllabus", 20, 5, 50.0, 40.0, true);
        assertTrue(examService.createExam(exam).isValid(), "Initial exam creation should succeed");

        Exam updated = new Exam(exam.getExamId(), "Updated Exam Title", "Updated syllabus", 45, 10, 100.0, 60.0, true);
        ValidationResult updateRes = examService.updateExam(updated);
        assertTrue(updateRes.isValid(), "Exam update with valid fields should succeed");

        Exam refreshed = null;
        for (Exam ex : examService.getAllExams()) {
            if (ex.getExamId() == exam.getExamId()) {
                refreshed = ex;
                break;
            }
        }
        assertNotNull(refreshed, "Updated exam must be present in catalog");
        assertEquals("Updated Exam Title", refreshed.getTitle());
        assertEquals(45, refreshed.getDurationMinutes());
        assertEquals(100.0, refreshed.getTotalMarks());

        Question q = new Question(0, "TempSubject", "Disposable question statement?",
                "Opt A", "Opt B", "Opt C", "Opt D", "A", 10.0);
        assertTrue(examService.addQuestionToBank(q, exam.getExamId()).isValid(), "Adding question linked to exam should succeed");
        assertEquals(1, examService.getQuestionsForExam(exam.getExamId()).size());

        ValidationResult deleteRes = examService.deleteQuestionFromBank(q.getQuestionId());
        assertTrue(deleteRes.isValid(), "Deleting existing question must succeed");
        assertEquals(0, examService.getQuestionsForExam(exam.getExamId()).size(), "Deleted question must be removed from mapped exam");

        boolean foundInBank = false;
        for (Question item : examService.getAllQuestionBank()) {
            if (item.getQuestionId() == q.getQuestionId()) {
                foundInBank = true;
                break;
            }
        }
        assertFalse(foundInBank, "Deleted question must not remain in Question Bank");
    }

    public void testUpdateQuestionInBankAndExamSync() {
        setUp();
        Exam exam = new Exam(0, "Question Update Sync Exam", "Verifies question edits sync to linked exams", 15, 1, 10.0, 50.0, true);
        assertTrue(examService.createExam(exam).isValid());

        Question original = new Question(0, "Networking", "Old TCP port for HTTP?",
                "21", "80", "25", "110", "B", 10.0);
        assertTrue(examService.addQuestionToBank(original, exam.getExamId()).isValid());

        Question edited = new Question(original.getQuestionId(), "Web Security", "Standard port for HTTPS TLS?",
                "80", "443", "22", "8080", "B", 15.0);
        ValidationResult updateRes = examService.updateQuestionInBank(edited);
        assertTrue(updateRes.isValid(), "Updating existing question should succeed");

        List<Question> mapped = examService.getQuestionsForExam(exam.getExamId());
        assertEquals(1, mapped.size());
        assertEquals("Web Security", mapped.get(0).getSubject(), "Updated subject must sync to linked exam");
        assertEquals("Standard port for HTTPS TLS?", mapped.get(0).getQuestionText(), "Updated text must sync");
        assertEquals("443", mapped.get(0).getOptionB(), "Updated option B must sync");
        assertEquals(15.0, mapped.get(0).getMarks(), "Updated marks must sync");
    }

    public void testDeleteExamPreservesBankQuestions() {
        setUp();
        Exam exam = new Exam(0, "Disposable Exam", "Will be deleted", 15, 1, 10.0, 50.0, true);
        assertTrue(examService.createExam(exam).isValid());
        int examId = exam.getExamId();

        Question linkedQ = new Question(0, "Architecture", "Should bank questions survive exam deletion?",
                "Yes", "No", "Maybe", "Never", "A", 10.0);
        assertTrue(examService.addQuestionToBank(linkedQ, examId).isValid());

        ValidationResult deleted = examService.deleteExam(examId);
        assertTrue(deleted.isValid(), "Deleting existing exam should succeed");

        boolean examExists = false;
        for (Exam ex : examService.getAllExams()) {
            if (ex.getExamId() == examId) {
                examExists = true;
                break;
            }
        }
        assertFalse(examExists, "Deleted exam must not remain in catalog");

        boolean qPreserved = false;
        for (Question q : examService.getAllQuestionBank()) {
            if (q.getQuestionId() == linkedQ.getQuestionId()) {
                qPreserved = true;
                break;
            }
        }
        assertTrue(qPreserved, "Uniquely linked questions must remain preserved in Question Bank after exam deletion");
    }
}
