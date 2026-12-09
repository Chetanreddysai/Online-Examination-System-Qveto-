package com.qveto.exam;

import com.qveto.exam.model.Exam;
import com.qveto.exam.model.ExamAttempt;
import com.qveto.exam.model.ExamResult;
import com.qveto.exam.model.Question;
import com.qveto.exam.model.SubmissionType;
import com.qveto.exam.model.User;
import com.qveto.exam.service.AuthService;
import com.qveto.exam.service.ExamService;
import com.qveto.exam.service.OfflineDataStore;
import com.qveto.exam.util.SessionManager;
import com.qveto.exam.validation.ValidationResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.qveto.exam.Assert.*;

/**
 * Verifies that Standalone / Offline mode persists users, exams, questions,
 * submitted history, and attempt answers to disk and restores them on restart.
 */
public class OfflinePersistenceTest {

    public void testUsersAndPasswordUpdatesPersistAcrossReload() throws Exception {
        Path prevPath = OfflineDataStore.getInstance().getStorePath();
        Path tempStore = Files.createTempFile("qveto_offline_users_", ".json");
        Files.deleteIfExists(tempStore);

        try {
            OfflineDataStore.getInstance().reload(tempStore);
            AuthService auth = new AuthService();
            SessionManager.logout();

            String email = "persist.student@qveto.com";
            ValidationResult reg = auth.register("Persist Student", email, "Pass@1234", "Pass@1234", "+91 90000 12345");
            assertTrue(reg.isValid(), "Registration should succeed in offline mode");

            User logged = auth.login(email, "Pass@1234");
            assertNotNull(logged, "New user should sign in immediately");

            ValidationResult prof = auth.updateProfile(logged.getUserId(), "Persist Updated", "+91 91111 22222");
            assertTrue(prof.isValid(), "Profile update should succeed");

            ValidationResult pwd = auth.updatePassword(logged.getUserId(), "Pass@1234", "NewPass@567", "NewPass@567");
            assertTrue(pwd.isValid(), "Password update should succeed");

            assertTrue(Files.exists(tempStore), "Offline JSON file must be written to disk");
            String rawJson = Files.readString(tempStore, StandardCharsets.UTF_8);
            assertFalse(rawJson.contains("Pass@1234"), "Raw old password must never be stored in JSON");
            assertFalse(rawJson.contains("NewPass@567"), "Raw new password must never be stored in JSON");

            // Simulate closing and restarting the application
            SessionManager.logout();
            OfflineDataStore.getInstance().reload(tempStore);

            AuthService restartedAuth = new AuthService();
            assertNull(restartedAuth.login(email, "Pass@1234"), "Old password must fail after reload");

            User reloadedUser = restartedAuth.login(email, "NewPass@567");
            assertNotNull(reloadedUser, "Registered user must authenticate with updated password after reload");
            assertEquals("Persist Updated", reloadedUser.getFullName(), "Updated display name must persist across reload");
            assertEquals("+91 91111 22222", reloadedUser.getPhone(), "Updated phone must persist across reload");
        } finally {
            SessionManager.logout();
            OfflineDataStore.getInstance().reload(prevPath);
            Files.deleteIfExists(tempStore);
        }
    }

    public void testExamsQuestionsAndSubmittedHistoryPersistAcrossReload() throws Exception {
        Path prevPath = OfflineDataStore.getInstance().getStorePath();
        Path tempStore = Files.createTempFile("qveto_offline_exams_", ".json");
        Files.deleteIfExists(tempStore);

        try {
            OfflineDataStore.getInstance().reload(tempStore);
            AuthService auth = new AuthService();
            ExamService examService = new ExamService();

            User student = auth.login("student1@qveto.com", "Student@123");
            assertNotNull(student, "Seeded student must login");

            Exam customExam = new Exam(0, "Persistent Offline Exam", "Tests reload persistence", 25, 1, 20.0, 50.0, true);
            assertTrue(examService.createExam(customExam).isValid(), "Exam creation should succeed");
            int createdExamId = customExam.getExamId();
            assertTrue(createdExamId > 0, "Created exam should get an ID");

            Question customQuestion = new Question(0, "Networking", "Which protocol is stateless by design?",
                    "FTP", "HTTP", "SMTP", "SSH", "B", 20.0);
            assertTrue(examService.addQuestionToBank(customQuestion, createdExamId).isValid(), "Question creation should succeed");

            ExamAttempt attempt = examService.startAttempt(student.getUserId(), createdExamId);
            examService.recordAnswer(attempt.getAttemptId(), customQuestion.getQuestionId(), "B");

            Map<Integer, String> selected = new HashMap<>();
            selected.put(customQuestion.getQuestionId(), "B");
            List<Question> examQuestions = examService.getQuestionsForExam(createdExamId);

            ExamResult submitted = examService.gradeAttempt(
                    attempt.getAttemptId(), student.getUserId(), customExam, examQuestions, selected, SubmissionType.MANUAL
            );
            assertEquals(20.0, submitted.getScore(), "Initial submission score should match");

            // Also verify exam active-status toggle persists
            assertTrue(examService.toggleExamStatus(createdExamId), "Toggling custom exam should succeed");

            // Simulate server restart by reloading exclusively from JSON on disk
            OfflineDataStore.getInstance().reload(tempStore);
            ExamService restartedExamService = new ExamService();

            Exam foundExam = null;
            for (Exam ex : restartedExamService.getAvailableExams()) {
                if (ex.getExamId() == createdExamId) {
                    foundExam = ex;
                    break;
                }
            }
            assertNotNull(foundExam, "Created exam must still exist after reload");
            assertEquals("Persistent Offline Exam", foundExam.getTitle());
            assertFalse(foundExam.isActive(), "Toggled inactive state must persist across reload");

            List<Question> reloadedQuestions = restartedExamService.getQuestionsForExam(createdExamId);
            assertEquals(1, reloadedQuestions.size(), "Mapped question must persist across reload");
            assertEquals("Which protocol is stateless by design?", reloadedQuestions.get(0).getQuestionText());

            List<ExamResult> history = restartedExamService.getStudentHistory(student.getUserId());
            ExamResult reloadedResult = null;
            for (ExamResult r : history) {
                if (r.getAttemptId() == attempt.getAttemptId()) {
                    reloadedResult = r;
                    break;
                }
            }
            assertNotNull(reloadedResult, "Submitted test must appear in student history after reload");
            assertEquals(100.0, reloadedResult.getPercentage(), "Persisted percentage must match");
            assertEquals("Aarav Patel", reloadedResult.getStudentName(), "Student name must persist");

            Map<Integer, String> reloadedAnswers = restartedExamService.getAnswersForAttempt(attempt.getAttemptId());
            assertEquals("B", reloadedAnswers.get(customQuestion.getQuestionId()), "Recorded answer option must persist for review");
        } finally {
            SessionManager.logout();
            OfflineDataStore.getInstance().reload(prevPath);
            Files.deleteIfExists(tempStore);
        }
    }
}
