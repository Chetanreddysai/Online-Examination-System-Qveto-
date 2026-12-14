package com.qveto.exam.service;

import com.qveto.exam.dao.AttemptDAO;
import com.qveto.exam.dao.ExamDAO;
import com.qveto.exam.dao.QuestionDAO;
import com.qveto.exam.dao.ResultDAO;
import com.qveto.exam.model.*;
import com.qveto.exam.util.DBConnection;
import com.qveto.exam.validation.InputValidator;
import com.qveto.exam.validation.ValidationResult;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Service managing examination workflows, question banks, scoring, and history.
 * Delegates to JDBC DAOs when MySQL is reachable and falls back to OfflineDataStore
 * (disk-persisted JSON snapshot) in Standalone / Offline Mode.
 */
public class ExamService {

    private final ExamDAO examDAO;
    private final QuestionDAO questionDAO;
    private final AttemptDAO attemptDAO;
    private final ResultDAO resultDAO;

    public ExamService() {
        this.examDAO = new ExamDAO();
        this.questionDAO = new QuestionDAO();
        this.attemptDAO = new AttemptDAO();
        this.resultDAO = new ResultDAO();
    }

    private OfflineDataStore store() {
        return OfflineDataStore.getInstance();
    }

    public List<Exam> getAvailableExams() {
        if (DBConnection.isDatabaseConnected()) {
            List<Exam> exams = examDAO.getAllActiveExams();
            if (!exams.isEmpty()) {
                return exams;
            }
        }
        return new ArrayList<>(store().exams());
    }

    /**
     * Retrieves all configured examinations (active and inactive) for Admin management.
     */
    public List<Exam> getAllExams() {
        if (DBConnection.isDatabaseConnected()) {
            List<Exam> exams = examDAO.getAllExams();
            if (!exams.isEmpty()) {
                return exams;
            }
        }
        return new ArrayList<>(store().exams());
    }

    public List<Question> getQuestionsForExam(int examId) {
        if (DBConnection.isDatabaseConnected()) {
            List<Question> questions = questionDAO.getQuestionsForExam(examId);
            if (!questions.isEmpty()) {
                return questions;
            }
        }
        List<Question> list = store().examQuestions().get(examId);
        return list != null ? new ArrayList<>(list) : Collections.emptyList();
    }

    /**
     * Retrieves all questions in the central question bank.
     */
    public List<Question> getAllQuestionBank() {
        if (DBConnection.isDatabaseConnected()) {
            List<Question> questions = questionDAO.getAllQuestions();
            if (!questions.isEmpty()) {
                return questions;
            }
        }
        List<Question> all = new ArrayList<>(store().standaloneQuestions());
        for (List<Question> list : store().examQuestions().values()) {
            for (Question q : list) {
                if (!all.contains(q)) {
                    all.add(q);
                }
            }
        }
        return all;
    }

    /**
     * Creates a new examination paper with input validation and persistence.
     */
    public ValidationResult createExam(Exam exam) {
        if (exam == null) {
            return ValidationResult.failure("Exam payload cannot be null.");
        }

        ValidationResult val = InputValidator.validateExam(
                exam.getTitle(),
                exam.getDurationMinutes(),
                exam.getTotalQuestions(),
                exam.getTotalMarks(),
                exam.getPassingPercentage()
        );
        if (!val.isValid()) {
            return val;
        }

        if (DBConnection.isDatabaseConnected()) {
            boolean created = examDAO.createExam(exam);
            if (!created) {
                return ValidationResult.failure("Database error while creating exam.");
            }
            return ValidationResult.success();
        }

        // Offline persistent store
        if (exam.getExamId() <= 0) {
            exam.setExamId(store().nextExamId());
        }
        store().exams().add(exam);
        store().save();
        return ValidationResult.success();
    }

    /**
     * Updates configuration details of an existing examination paper.
     */
    public ValidationResult updateExam(Exam updatedExam) {
        if (updatedExam == null || updatedExam.getExamId() <= 0) {
            return ValidationResult.failure("Valid examination payload with ID is required.");
        }

        ValidationResult val = InputValidator.validateExam(
                updatedExam.getTitle(),
                updatedExam.getDurationMinutes(),
                updatedExam.getTotalQuestions(),
                updatedExam.getTotalMarks(),
                updatedExam.getPassingPercentage()
        );
        if (!val.isValid()) {
            return val;
        }

        if (DBConnection.isDatabaseConnected()) {
            boolean saved = examDAO.updateExam(updatedExam);
            if (!saved) {
                return ValidationResult.failure("Examination not found or database update failed.");
            }
            return ValidationResult.success();
        }

        for (Exam existing : store().exams()) {
            if (existing.getExamId() == updatedExam.getExamId()) {
                existing.setTitle(updatedExam.getTitle().trim());
                existing.setDescription(updatedExam.getDescription());
                existing.setDurationMinutes(updatedExam.getDurationMinutes());
                existing.setTotalQuestions(updatedExam.getTotalQuestions());
                existing.setTotalMarks(updatedExam.getTotalMarks());
                existing.setPassingPercentage(updatedExam.getPassingPercentage());
                existing.setActive(updatedExam.isActive());
                store().save();
                return ValidationResult.success();
            }
        }
        return ValidationResult.failure("Examination not found.");
    }

    /**
     * Adds a new multiple-choice question to the question bank and optionally maps it to an exam.
     */
    public ValidationResult addQuestionToBank(Question question, Integer targetExamId) {
        if (question == null) {
            return ValidationResult.failure("Question cannot be null.");
        }

        ValidationResult val = InputValidator.validateQuestion(
                question.getSubject(),
                question.getQuestionText(),
                question.getOptionA(),
                question.getOptionB(),
                question.getOptionC(),
                question.getOptionD(),
                question.getCorrectOption()
        );
        if (!val.isValid()) {
            return val;
        }

        if (DBConnection.isDatabaseConnected()) {
            boolean added = questionDAO.addQuestion(question);
            if (!added) {
                return ValidationResult.failure("Database error while adding question.");
            }
            if (targetExamId != null && targetExamId > 0) {
                int order = questionDAO.getQuestionsForExam(targetExamId).size() + 1;
                questionDAO.linkQuestionToExam(targetExamId, question.getQuestionId(), order);
            }
            return ValidationResult.success();
        }

        // Offline persistent store
        if (question.getQuestionId() <= 0) {
            question.setQuestionId(store().nextQuestionId());
        }
        if (targetExamId != null && targetExamId > 0) {
            store().examQuestions().computeIfAbsent(targetExamId, k -> new CopyOnWriteArrayList<>()).add(question);
        } else {
            store().standaloneQuestions().add(question);
        }
        store().save();

        return ValidationResult.success();
    }

    /**
     * Updates an existing question across the central Question Bank and any linked exams.
     */
    public ValidationResult updateQuestionInBank(Question updated) {
        if (updated == null || updated.getQuestionId() <= 0) {
            return ValidationResult.failure("Valid question payload with ID is required.");
        }

        ValidationResult val = InputValidator.validateQuestion(
                updated.getSubject(),
                updated.getQuestionText(),
                updated.getOptionA(),
                updated.getOptionB(),
                updated.getOptionC(),
                updated.getOptionD(),
                updated.getCorrectOption()
        );
        if (!val.isValid()) {
            return val;
        }

        if (DBConnection.isDatabaseConnected()) {
            boolean saved = questionDAO.updateQuestion(updated);
            if (!saved) {
                return ValidationResult.failure("Question not found or database update failed.");
            }
            return ValidationResult.success();
        }

        boolean found = false;
        for (Question q : store().standaloneQuestions()) {
            if (q.getQuestionId() == updated.getQuestionId()) {
                copyQuestionFields(updated, q);
                found = true;
            }
        }
        for (List<Question> mapped : store().examQuestions().values()) {
            for (Question q : mapped) {
                if (q.getQuestionId() == updated.getQuestionId()) {
                    copyQuestionFields(updated, q);
                    found = true;
                }
            }
        }

        if (!found) {
            return ValidationResult.failure("Question not found in central question bank.");
        }
        store().save();
        return ValidationResult.success();
    }

    private void copyQuestionFields(Question src, Question dest) {
        dest.setSubject(src.getSubject().trim());
        dest.setQuestionText(src.getQuestionText().trim());
        dest.setOptionA(src.getOptionA().trim());
        dest.setOptionB(src.getOptionB().trim());
        dest.setOptionC(src.getOptionC().trim());
        dest.setOptionD(src.getOptionD().trim());
        dest.setCorrectOption(src.getCorrectOption().trim().toUpperCase());
        dest.setMarks(src.getMarks());
    }

    /**
     * Deletes a question permanently from the reusable Question Bank and unlinks it from any exams.
     */
    public ValidationResult deleteQuestionFromBank(int questionId) {
        if (questionId <= 0) {
            return ValidationResult.failure("Valid question ID is required.");
        }

        if (DBConnection.isDatabaseConnected()) {
            boolean deleted = questionDAO.deleteQuestion(questionId);
            if (!deleted) {
                return ValidationResult.failure("Question not found or database delete failed.");
            }
            return ValidationResult.success();
        }

        boolean removed = store().standaloneQuestions().removeIf(q -> q.getQuestionId() == questionId);
        for (List<Question> mapped : store().examQuestions().values()) {
            if (mapped.removeIf(q -> q.getQuestionId() == questionId)) {
                removed = true;
            }
        }

        if (!removed) {
            return ValidationResult.failure("Question not found in central question bank.");
        }
        store().save();
        return ValidationResult.success();
    }

    /**
     * Toggles an exam's active status between active and inactive.
     */
    public boolean toggleExamStatus(int examId) {
        if (DBConnection.isDatabaseConnected()) {
            for (Exam ex : getAllExams()) {
                if (ex.getExamId() == examId) {
                    boolean newStatus = !ex.isActive();
                    ex.setActive(newStatus);
                    examDAO.toggleActive(examId, newStatus);
                    return true;
                }
            }
            return false;
        }
        for (Exam ex : store().exams()) {
            if (ex.getExamId() == examId) {
                boolean newStatus = !ex.isActive();
                ex.setActive(newStatus);
                store().save();
                return true;
            }
        }
        return false;
    }

    /**
     * Deletes an examination paper while keeping any uniquely linked questions in the reusable bank.
     */
    public ValidationResult deleteExam(int examId) {
        if (examId <= 0) {
            return ValidationResult.failure("Valid examination ID is required.");
        }

        if (DBConnection.isDatabaseConnected()) {
            boolean deleted = examDAO.deleteExam(examId);
            if (!deleted) {
                return ValidationResult.failure("Examination not found or database delete failed.");
            }
            return ValidationResult.success();
        }

        boolean removed = store().exams().removeIf(ex -> ex.getExamId() == examId);
        if (!removed) {
            return ValidationResult.failure("Examination not found.");
        }

        List<Question> orphaned = store().examQuestions().remove(examId);
        if (orphaned != null) {
            for (Question q : orphaned) {
                preserveQuestionInStandaloneIfUnlinked(q);
            }
        }
        store().save();
        return ValidationResult.success();
    }

    /**
     * Links an existing question from the reusable Question Bank to a specific exam.
     */
    public ValidationResult linkExistingQuestionToExam(int examId, int questionId) {
        if (examId <= 0 || questionId <= 0) {
            return ValidationResult.failure("Valid examination and question IDs are required.");
        }

        Exam targetExam = null;
        for (Exam ex : getAllExams()) {
            if (ex.getExamId() == examId) {
                targetExam = ex;
                break;
            }
        }
        if (targetExam == null) {
            return ValidationResult.failure("Target examination not found.");
        }

        Question targetQuestion = null;
        for (Question q : getAllQuestionBank()) {
            if (q.getQuestionId() == questionId) {
                targetQuestion = q;
                break;
            }
        }
        if (targetQuestion == null) {
            return ValidationResult.failure("Question not found in central question bank.");
        }

        for (Question existing : getQuestionsForExam(examId)) {
            if (existing.getQuestionId() == questionId) {
                return ValidationResult.failure("This question is already linked to the selected examination.");
            }
        }

        if (DBConnection.isDatabaseConnected()) {
            int order = questionDAO.getQuestionsForExam(examId).size() + 1;
            boolean linked = questionDAO.linkQuestionToExam(examId, questionId, order);
            if (!linked) {
                return ValidationResult.failure("Database error while linking question to examination.");
            }
            return ValidationResult.success();
        }

        store().examQuestions().computeIfAbsent(examId, k -> new CopyOnWriteArrayList<>()).add(targetQuestion);
        store().save();
        return ValidationResult.success();
    }

    /**
     * Unlinks a question from an exam while preserving it in the reusable question bank.
     */
    public ValidationResult unlinkQuestionFromExam(int examId, int questionId) {
        if (examId <= 0 || questionId <= 0) {
            return ValidationResult.failure("Valid examination and question IDs are required.");
        }

        if (DBConnection.isDatabaseConnected()) {
            boolean removed = questionDAO.unlinkQuestionFromExam(examId, questionId);
            if (!removed) {
                return ValidationResult.failure("Question mapping not found for this examination.");
            }
            return ValidationResult.success();
        }

        List<Question> mapped = store().examQuestions().get(examId);
        if (mapped == null) {
            return ValidationResult.failure("Question mapping not found for this examination.");
        }

        Question removedQuestion = null;
        for (Question q : mapped) {
            if (q.getQuestionId() == questionId) {
                removedQuestion = q;
                break;
            }
        }
        if (removedQuestion == null) {
            return ValidationResult.failure("Question is not currently linked to this examination.");
        }

        mapped.remove(removedQuestion);
        preserveQuestionInStandaloneIfUnlinked(removedQuestion);

        store().save();
        return ValidationResult.success();
    }

    private void preserveQuestionInStandaloneIfUnlinked(Question question) {
        if (question == null) {
            return;
        }
        int qId = question.getQuestionId();
        for (List<Question> otherList : store().examQuestions().values()) {
            for (Question q : otherList) {
                if (q.getQuestionId() == qId) {
                    return;
                }
            }
        }
        for (Question q : store().standaloneQuestions()) {
            if (q.getQuestionId() == qId) {
                return;
            }
        }
        store().standaloneQuestions().add(question);
    }

    /**
     * Initializes a new student exam attempt session.
     */
    public ExamAttempt startAttempt(int userId, int examId) {
        if (DBConnection.isDatabaseConnected()) {
            ExamAttempt attempt = attemptDAO.createAttempt(userId, examId);
            if (attempt != null) {
                return attempt;
            }
        }
        ExamAttempt mockAttempt = new ExamAttempt();
        mockAttempt.setAttemptId(store().nextAttemptId());
        mockAttempt.setUserId(userId);
        mockAttempt.setExamId(examId);
        mockAttempt.setStatus(AttemptStatus.IN_PROGRESS);
        mockAttempt.setStartTime(new java.sql.Timestamp(System.currentTimeMillis()));
        return mockAttempt;
    }

    /**
     * Persists candidate's answer for a question during navigation.
     */
    public boolean recordAnswer(int attemptId, int questionId, String selectedOption) {
        if (DBConnection.isDatabaseConnected()) {
            return attemptDAO.saveAnswer(attemptId, questionId, selectedOption);
        }
        Map<Integer, String> answers = store().attemptAnswers().computeIfAbsent(attemptId, k -> new ConcurrentHashMap<>());
        if (selectedOption != null && !selectedOption.trim().isEmpty()) {
            answers.put(questionId, selectedOption.trim());
        } else {
            answers.remove(questionId);
        }
        store().save();
        return true;
    }

    /**
     * Marks an in-progress exam attempt as ABANDONED when a session is closed or interrupted.
     */
    public boolean abandonAttempt(int attemptId) {
        if (DBConnection.isDatabaseConnected()) {
            return attemptDAO.completeAttempt(attemptId, null, AttemptStatus.ABANDONED, 0.0, 0.0, false);
        }
        return true;
    }

    /**
     * Checks if an attempt is locked in a terminal state (SUBMITTED, TIMED_OUT, ABANDONED).
     */
    public boolean isAttemptLocked(int attemptId) {
        if (DBConnection.isDatabaseConnected()) {
            return attemptDAO.isAttemptLocked(attemptId);
        }
        return false;
    }

    /**
     * Calculates score, marks, percentage, and passed state given student's answers,
     * and finalizes the attempt record.
     */
    public ExamResult gradeAttempt(int attemptId, int userId, Exam exam, List<Question> questions,
                                   Map<Integer, String> selectedAnswers, SubmissionType submissionType) {
        int totalQuestions = questions.size();
        int answeredCount = 0;
        int correctCount = 0;
        int incorrectCount = 0;
        double totalScore = 0.0;
        double maxMarks = exam.getTotalMarks();

        for (Question q : questions) {
            String studentChoice = selectedAnswers.get(q.getQuestionId());
            if (studentChoice != null && !studentChoice.trim().isEmpty()) {
                answeredCount++;
                if (studentChoice.equalsIgnoreCase(q.getCorrectOption())) {
                    correctCount++;
                    totalScore += q.getMarks();
                } else {
                    incorrectCount++;
                }
            }
        }

        double percentage = maxMarks > 0 ? (totalScore / maxMarks) * 100.0 : 0.0;
        boolean passed = percentage >= exam.getPassingPercentage();

        ExamResult result = new ExamResult(
                0, attemptId, userId, exam.getExamId(),
                totalQuestions, answeredCount, correctCount, incorrectCount,
                totalScore, maxMarks, percentage, passed,
                new java.sql.Timestamp(System.currentTimeMillis())
        );
        result.setExamTitle(exam.getTitle());
        for (User u : store().users().values()) {
            if (u.getUserId() == userId) {
                result.setStudentName(u.getFullName());
                break;
            }
        }

        if (DBConnection.isDatabaseConnected()) {
            resultDAO.saveResult(result);
            AttemptStatus status = (submissionType == SubmissionType.AUTO_TIMEOUT)
                    ? AttemptStatus.TIMED_OUT : AttemptStatus.SUBMITTED;
            attemptDAO.completeAttempt(attemptId, submissionType, status, totalScore, percentage, passed);
            return result;
        }

        // Persist offline submission to local JSON store
        if (result.getResultId() <= 0) {
            result.setResultId(store().nextResultId());
        }
        store().results().add(0, result);
        store().attemptAnswers().put(attemptId, new ConcurrentHashMap<>(selectedAnswers));
        store().save();

        return result;
    }

    /**
     * Overload for backward compatibility defaulting to manual submission.
     */
    public ExamResult gradeAttempt(int attemptId, int userId, Exam exam, List<Question> questions, Map<Integer, String> selectedAnswers) {
        return gradeAttempt(attemptId, userId, exam, questions, selectedAnswers, SubmissionType.MANUAL);
    }

    /**
     * Retrieves examination history for a specific candidate.
     */
    public List<ExamResult> getStudentHistory(int userId) {
        if (DBConnection.isDatabaseConnected()) {
            List<ExamResult> results = resultDAO.getResultsByUser(userId);
            if (!results.isEmpty()) {
                return results;
            }
        }
        List<ExamResult> userHistory = new ArrayList<>();
        for (ExamResult r : store().results()) {
            if (r.getUserId() == userId) {
                userHistory.add(r);
            }
        }
        return userHistory;
    }

    /**
     * Retrieves all candidate examination results across all exams and students.
     */
    public List<ExamResult> getAllCandidateResults() {
        if (DBConnection.isDatabaseConnected()) {
            List<ExamResult> results = resultDAO.getAllResults();
            if (!results.isEmpty()) {
                return results;
            }
        }
        return new ArrayList<>(store().results());
    }

    /**
     * Retrieves answers selected for a specific attempt for detailed review.
     */
    public Map<Integer, String> getAnswersForAttempt(int attemptId) {
        if (DBConnection.isDatabaseConnected()) {
            Map<Integer, String> dbAnswers = attemptDAO.getAnswersForAttempt(attemptId);
            if (!dbAnswers.isEmpty()) {
                return dbAnswers;
            }
        }
        Map<Integer, String> saved = store().attemptAnswers().get(attemptId);
        return saved != null ? new HashMap<>(saved) : Collections.emptyMap();
    }

    /**
     * Exports candidate assessment results to a CSV spreadsheet file.
     */
    public boolean exportResultsToCSV(File file, List<ExamResult> results) {
        if (file == null || results == null) {
            return false;
        }

        try (PrintWriter writer = new PrintWriter(new FileWriter(file))) {
            // Write CSV Header
            writer.println("Result ID,Candidate Name,Exam Title,Total Questions,Answered,Correct,Incorrect,Score,Total Marks,Percentage,Outcome,Graded At");

            for (ExamResult r : results) {
                writer.printf("%d,\"%s\",\"%s\",%d,%d,%d,%d,%.2f,%.2f,%.2f%%,%s,\"%s\"%n",
                        r.getResultId(),
                        r.getStudentName() != null ? r.getStudentName().replace("\"", "\"\"") : "Candidate",
                        r.getExamTitle() != null ? r.getExamTitle().replace("\"", "\"\"") : "Exam",
                        r.getTotalQuestions(),
                        r.getAnsweredCount(),
                        r.getCorrectCount(),
                        r.getIncorrectCount(),
                        r.getScore(),
                        r.getTotalMarks(),
                        r.getPercentage(),
                        r.isPassed() ? "PASSED" : "FAILED",
                        r.getGradedAt() != null ? r.getGradedAt().toString() : ""
                );
            }
            return true;
        } catch (IOException e) {
            System.err.println("[ExamService] exportResultsToCSV error: " + e.getMessage());
            return false;
        }
    }
}
