package com.qveto.exam.service;

import com.qveto.exam.model.Exam;
import com.qveto.exam.model.ExamResult;
import com.qveto.exam.model.Question;
import com.qveto.exam.model.Role;
import com.qveto.exam.model.User;
import com.qveto.exam.util.PasswordUtil;
import com.qveto.exam.web.JsonUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Timestamp;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Local JSON persistence store for Standalone / Offline Mode when MySQL is unavailable.
 * Persists users (with SHA-256 password hashes), exams, question bank mappings,
 * submitted examination results, and candidate answer selections across restarts.
 */
public final class OfflineDataStore {

    public static final String STORE_PATH_PROPERTY = "qveto.offline.store";
    public static final String DEFAULT_STORE_PATH = "data/qveto-local.json";

    private static final OfflineDataStore INSTANCE = new OfflineDataStore();

    private final Object lock = new Object();
    private final Map<String, User> users = new ConcurrentHashMap<>();
    private final Map<String, String> passwordHashes = new ConcurrentHashMap<>();
    private final List<Exam> exams = new CopyOnWriteArrayList<>();
    private final Map<Integer, List<Question>> examQuestions = new ConcurrentHashMap<>();
    private final List<Question> standaloneQuestions = new CopyOnWriteArrayList<>();
    private final List<ExamResult> results = new CopyOnWriteArrayList<>();
    private final Map<Integer, Map<Integer, String>> attemptAnswers = new ConcurrentHashMap<>();

    private Path storePath;

    private OfflineDataStore() {
        reloadFromConfiguredPath();
    }

    public static OfflineDataStore getInstance() {
        return INSTANCE;
    }

    /**
     * Reloads offline data from the configured system property path (or default path).
     * If the file exists on disk, its contents replace the seeded demo data.
     */
    public void reloadFromConfiguredPath() {
        String configured = System.getProperty(STORE_PATH_PROPERTY, DEFAULT_STORE_PATH);
        reload(Paths.get(configured));
    }

    /**
     * Reloads offline state from the specified JSON file path.
     * Useful both on startup and in automated restart tests.
     */
    public void reload(Path path) {
        synchronized (lock) {
            this.storePath = path != null ? path : Paths.get(DEFAULT_STORE_PATH);
            seedDefaults();
            if (Files.exists(this.storePath) && Files.isRegularFile(this.storePath)) {
                try {
                    String raw = Files.readString(this.storePath, StandardCharsets.UTF_8);
                    if (raw != null && !raw.trim().isEmpty()) {
                        Map<String, Object> root = JsonUtil.parseObject(raw);
                        applySnapshot(root);
                    }
                } catch (Exception e) {
                    System.err.println("[OfflineDataStore] Failed to read " + this.storePath + ", using seed defaults: " + e.getMessage());
                }
            } else {
                save();
            }
        }
    }

    public Path getStorePath() {
        synchronized (lock) {
            return storePath;
        }
    }

    public Map<String, User> users() {
        return users;
    }

    public Map<String, String> passwordHashes() {
        return passwordHashes;
    }

    public List<Exam> exams() {
        return exams;
    }

    public Map<Integer, List<Question>> examQuestions() {
        return examQuestions;
    }

    public List<Question> standaloneQuestions() {
        return standaloneQuestions;
    }

    public List<ExamResult> results() {
        return results;
    }

    public Map<Integer, Map<Integer, String>> attemptAnswers() {
        return attemptAnswers;
    }

    public int nextUserId() {
        int max = 9;
        for (User u : users.values()) {
            if (u.getUserId() > max) max = u.getUserId();
        }
        return max + 1;
    }

    public int nextExamId() {
        int max = 9;
        for (Exam ex : exams) {
            if (ex.getExamId() > max) max = ex.getExamId();
        }
        return max + 1;
    }

    public int nextQuestionId() {
        int max = 199;
        for (Question q : standaloneQuestions) {
            if (q.getQuestionId() > max) max = q.getQuestionId();
        }
        for (List<Question> list : examQuestions.values()) {
            for (Question q : list) {
                if (q.getQuestionId() > max) max = q.getQuestionId();
            }
        }
        return max + 1;
    }

    public int nextAttemptId() {
        int max = 999;
        for (ExamResult r : results) {
            if (r.getAttemptId() > max) max = r.getAttemptId();
        }
        for (Integer id : attemptAnswers.keySet()) {
            if (id != null && id > max) max = id;
        }
        return max + 1;
    }

    public int nextResultId() {
        int max = 9;
        for (ExamResult r : results) {
            if (r.getResultId() > max) max = r.getResultId();
        }
        return max + 1;
    }

    /**
     * Atomically writes the current offline snapshot to disk as JSON.
     */
    public void save() {
        synchronized (lock) {
            if (storePath == null) {
                return;
            }
            try {
                Path parent = storePath.toAbsolutePath().getParent();
                if (parent != null && !Files.exists(parent)) {
                    Files.createDirectories(parent);
                }

                String json = JsonUtil.stringify(buildSnapshot());
                Path tempFile = parent != null
                        ? parent.resolve(storePath.getFileName().toString() + ".tmp")
                        : Paths.get(storePath.getFileName().toString() + ".tmp");
                Files.writeString(tempFile, json, StandardCharsets.UTF_8);

                try {
                    Files.move(tempFile, storePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(tempFile, storePath, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                System.err.println("[OfflineDataStore] Failed to save offline snapshot to " + storePath + ": " + e.getMessage());
            }
        }
    }

    private void seedDefaults() {
        users.clear();
        passwordHashes.clear();
        exams.clear();
        examQuestions.clear();
        standaloneQuestions.clear();
        results.clear();
        attemptAnswers.clear();

        seedUser(1, "System Administrator", "admin@qveto.com", "Admin@123", Role.ADMIN, "+91 98765 00001");
        seedUser(2, "Aarav Patel", "student1@qveto.com", "Student@123", Role.STUDENT, "+91 98765 00002");
        seedUser(3, "Diya Sharma", "student2@qveto.com", "Student@123", Role.STUDENT, "+91 98765 00003");

        Exam ex1 = new Exam(1, "Java Core & Swing Fundamentals",
                "Timed assessment evaluating core Java concepts, OOP, multithreading, and Swing GUI architecture.",
                15, 5, 50.00, 50.00, true);
        Exam ex2 = new Exam(2, "Database Management Systems & SQL",
                "Comprehensive assessment covering relational databases, normalization, SQL queries, and JDBC transactions.",
                20, 5, 50.00, 50.00, true);
        exams.add(ex1);
        exams.add(ex2);

        List<Question> javaQuestions = new CopyOnWriteArrayList<>(Arrays.asList(
                new Question(1, "Java", "Which of the following is NOT a Java primitive data type?", "int", "boolean", "String", "char", "C", 10.0),
                new Question(2, "Java", "Which keyword is used to prevent method overriding in Java?", "static", "final", "abstract", "protected", "B", 10.0),
                new Question(3, "Java", "What is the default layout manager for a Swing JFrame content pane?", "FlowLayout", "BorderLayout", "GridLayout", "CardLayout", "B", 10.0),
                new Question(4, "Java", "Which interface must a class implement to be executed as a background thread?", "Runnable", "Comparable", "Serializable", "Cloneable", "A", 10.0),
                new Question(5, "Java", "Which package contains the Java Swing components like JFrame and JButton?", "java.awt", "javax.swing", "java.util", "java.lang", "B", 10.0)
        ));
        examQuestions.put(1, javaQuestions);

        List<Question> dbQuestions = new CopyOnWriteArrayList<>(Arrays.asList(
                new Question(6, "DBMS", "Which SQL clause is used to filter records resulting from a GROUP BY statement?", "WHERE", "ORDER BY", "HAVING", "JOIN", "C", 10.0),
                new Question(7, "DBMS", "Which JDBC interface is used to execute parameterized SQL queries securely?", "Statement", "PreparedStatement", "CallableStatement", "ResultSet", "B", 10.0),
                new Question(8, "DBMS", "What type of relationship exists between an Exam and Question when a question can belong to multiple exams?", "One-to-One", "One-to-Many", "Many-to-Many", "Self-Referencing", "C", 10.0),
                new Question(9, "DBMS", "Which constraint ensures that all values in a database column are unique?", "PRIMARY KEY", "NOT NULL", "UNIQUE", "FOREIGN KEY", "C", 10.0),
                new Question(10, "DBMS", "What does ACID stand for in database transaction management?", "Atomicity, Consistency, Isolation, Durability", "Accuracy, Concurrency, Integrity, Durability", "Atomicity, Compatibility, Isolation, Dependency", "Access, Consistency, Indexing, Data", "A", 10.0)
        ));
        examQuestions.put(2, dbQuestions);

        ExamResult r1 = new ExamResult(1, 1, 2, 1, 5, 5, 4, 1, 40.0, 50.0, 80.0, true, new Timestamp(System.currentTimeMillis() - 7200000));
        r1.setExamTitle("Java Core & Swing Fundamentals");
        r1.setStudentName("Aarav Patel");
        results.add(r1);
        Map<Integer, String> r1Answers = new ConcurrentHashMap<>();
        r1Answers.put(1, "C");
        r1Answers.put(2, "B");
        r1Answers.put(3, "B");
        r1Answers.put(4, "A");
        r1Answers.put(5, "A");
        attemptAnswers.put(1, r1Answers);

        ExamResult r2 = new ExamResult(2, 2, 3, 2, 5, 5, 5, 0, 50.0, 50.0, 100.0, true, new Timestamp(System.currentTimeMillis() - 3600000));
        r2.setExamTitle("Database Management Systems & SQL");
        r2.setStudentName("Diya Sharma");
        results.add(r2);
        Map<Integer, String> r2Answers = new ConcurrentHashMap<>();
        r2Answers.put(6, "C");
        r2Answers.put(7, "B");
        r2Answers.put(8, "C");
        r2Answers.put(9, "C");
        r2Answers.put(10, "A");
        attemptAnswers.put(2, r2Answers);
    }

    private void seedUser(int id, String name, String email, String rawPassword, Role role, String phone) {
        String hash = PasswordUtil.hash(rawPassword);
        User user = new User(id, name, email, hash, role, phone, null);
        users.put(email, user);
        passwordHashes.put(email, hash);
    }

    private Map<String, Object> buildSnapshot() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", 1);

        List<Map<String, Object>> userList = new ArrayList<>();
        for (User u : users.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("userId", u.getUserId());
            m.put("fullName", u.getFullName());
            m.put("email", u.getEmail());
            String hash = passwordHashes.getOrDefault(u.getEmail(), u.getPasswordHash());
            m.put("passwordHash", hash != null ? hash : "");
            m.put("role", u.getRole() != null ? u.getRole().name() : Role.STUDENT.name());
            m.put("phone", u.getPhone());
            userList.add(m);
        }
        root.put("users", userList);

        List<Map<String, Object>> examList = new ArrayList<>();
        for (Exam ex : exams) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("examId", ex.getExamId());
            m.put("title", ex.getTitle());
            m.put("description", ex.getDescription());
            m.put("durationMinutes", ex.getDurationMinutes());
            m.put("totalQuestions", ex.getTotalQuestions());
            m.put("totalMarks", ex.getTotalMarks());
            m.put("passingPercentage", ex.getPassingPercentage());
            m.put("active", ex.isActive());
            examList.add(m);
        }
        root.put("exams", examList);

        Map<String, Object> mappedQuestions = new LinkedHashMap<>();
        for (Map.Entry<Integer, List<Question>> e : examQuestions.entrySet()) {
            List<Map<String, Object>> qList = new ArrayList<>();
            for (Question q : e.getValue()) {
                qList.add(questionToMap(q));
            }
            mappedQuestions.put(String.valueOf(e.getKey()), qList);
        }
        root.put("examQuestions", mappedQuestions);

        List<Map<String, Object>> standaloneList = new ArrayList<>();
        for (Question q : standaloneQuestions) {
            standaloneList.add(questionToMap(q));
        }
        root.put("standaloneQuestions", standaloneList);

        List<Map<String, Object>> resultList = new ArrayList<>();
        for (ExamResult r : results) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("resultId", r.getResultId());
            m.put("attemptId", r.getAttemptId());
            m.put("userId", r.getUserId());
            m.put("examId", r.getExamId());
            m.put("examTitle", r.getExamTitle());
            m.put("studentName", r.getStudentName());
            m.put("totalQuestions", r.getTotalQuestions());
            m.put("answeredCount", r.getAnsweredCount());
            m.put("correctCount", r.getCorrectCount());
            m.put("incorrectCount", r.getIncorrectCount());
            m.put("score", r.getScore());
            m.put("totalMarks", r.getTotalMarks());
            m.put("percentage", r.getPercentage());
            m.put("passed", r.isPassed());
            m.put("gradedAtMillis", r.getGradedAt() != null ? r.getGradedAt().getTime() : System.currentTimeMillis());
            resultList.add(m);
        }
        root.put("results", resultList);

        Map<String, Object> answersOut = new LinkedHashMap<>();
        for (Map.Entry<Integer, Map<Integer, String>> e : attemptAnswers.entrySet()) {
            Map<String, String> qMap = new LinkedHashMap<>();
            for (Map.Entry<Integer, String> ans : e.getValue().entrySet()) {
                qMap.put(String.valueOf(ans.getKey()), ans.getValue());
            }
            answersOut.put(String.valueOf(e.getKey()), qMap);
        }
        root.put("attemptAnswers", answersOut);

        return root;
    }

    @SuppressWarnings("unchecked")
    private void applySnapshot(Map<String, Object> root) {
        if (root == null) return;

        Object rawUsers = root.get("users");
        if (rawUsers instanceof List<?>) {
            users.clear();
            passwordHashes.clear();
            for (Object item : (List<?>) rawUsers) {
                if (!(item instanceof Map<?, ?>)) continue;
                Map<String, Object> m = toStringMap((Map<?, ?>) item);
                String email = JsonUtil.asString(m, "email");
                if (email == null || email.trim().isEmpty()) continue;
                String normalizedEmail = email.trim().toLowerCase();
                int userId = JsonUtil.asInt(m, "userId", nextUserId());
                String fullName = JsonUtil.asString(m, "fullName");
                String hash = JsonUtil.asString(m, "passwordHash");
                String roleStr = JsonUtil.asString(m, "role");
                Role role = "ADMIN".equalsIgnoreCase(roleStr) ? Role.ADMIN : Role.STUDENT;
                String phone = JsonUtil.asString(m, "phone");

                User user = new User(userId, fullName, normalizedEmail, hash, role, phone, null);
                users.put(normalizedEmail, user);
                if (hash != null && !hash.isEmpty()) {
                    passwordHashes.put(normalizedEmail, hash);
                }
            }
        }

        Object rawExams = root.get("exams");
        if (rawExams instanceof List<?>) {
            exams.clear();
            for (Object item : (List<?>) rawExams) {
                if (!(item instanceof Map<?, ?>)) continue;
                Map<String, Object> m = toStringMap((Map<?, ?>) item);
                Exam ex = new Exam(
                        JsonUtil.asInt(m, "examId", nextExamId()),
                        JsonUtil.asString(m, "title"),
                        JsonUtil.asString(m, "description"),
                        JsonUtil.asInt(m, "durationMinutes", 30),
                        JsonUtil.asInt(m, "totalQuestions", 5),
                        JsonUtil.asDouble(m, "totalMarks", 50.0),
                        JsonUtil.asDouble(m, "passingPercentage", 50.0),
                        JsonUtil.asBoolean(m, "active", true)
                );
                exams.add(ex);
            }
        }

        Object rawExamQuestions = root.get("examQuestions");
        if (rawExamQuestions instanceof Map<?, ?>) {
            examQuestions.clear();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) rawExamQuestions).entrySet()) {
                try {
                    int examId = Integer.parseInt(String.valueOf(entry.getKey()));
                    List<Question> qList = new CopyOnWriteArrayList<>();
                    if (entry.getValue() instanceof List<?>) {
                        for (Object qObj : (List<?>) entry.getValue()) {
                            if (qObj instanceof Map<?, ?>) {
                                qList.add(mapToQuestion(toStringMap((Map<?, ?>) qObj)));
                            }
                        }
                    }
                    examQuestions.put(examId, qList);
                } catch (NumberFormatException ignored) {}
            }
        }

        Object rawStandalone = root.get("standaloneQuestions");
        if (rawStandalone instanceof List<?>) {
            standaloneQuestions.clear();
            for (Object qObj : (List<?>) rawStandalone) {
                if (qObj instanceof Map<?, ?>) {
                    standaloneQuestions.add(mapToQuestion(toStringMap((Map<?, ?>) qObj)));
                }
            }
        }

        Object rawResults = root.get("results");
        if (rawResults instanceof List<?>) {
            results.clear();
            for (Object rObj : (List<?>) rawResults) {
                if (!(rObj instanceof Map<?, ?>)) continue;
                Map<String, Object> m = toStringMap((Map<?, ?>) rObj);
                long gradedMillis = asLong(m, "gradedAtMillis", System.currentTimeMillis());
                ExamResult r = new ExamResult(
                        JsonUtil.asInt(m, "resultId", nextResultId()),
                        JsonUtil.asInt(m, "attemptId", 1000),
                        JsonUtil.asInt(m, "userId", 0),
                        JsonUtil.asInt(m, "examId", 0),
                        JsonUtil.asInt(m, "totalQuestions", 0),
                        JsonUtil.asInt(m, "answeredCount", 0),
                        JsonUtil.asInt(m, "correctCount", 0),
                        JsonUtil.asInt(m, "incorrectCount", 0),
                        JsonUtil.asDouble(m, "score", 0.0),
                        JsonUtil.asDouble(m, "totalMarks", 0.0),
                        JsonUtil.asDouble(m, "percentage", 0.0),
                        JsonUtil.asBoolean(m, "passed", false),
                        new Timestamp(gradedMillis)
                );
                r.setExamTitle(JsonUtil.asString(m, "examTitle"));
                r.setStudentName(JsonUtil.asString(m, "studentName"));
                results.add(r);
            }
        }

        Object rawAttemptAnswers = root.get("attemptAnswers");
        if (rawAttemptAnswers instanceof Map<?, ?>) {
            attemptAnswers.clear();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) rawAttemptAnswers).entrySet()) {
                try {
                    int attemptId = Integer.parseInt(String.valueOf(e.getKey()));
                    Map<Integer, String> ansMap = new ConcurrentHashMap<>();
                    if (e.getValue() instanceof Map<?, ?>) {
                        for (Map.Entry<?, ?> qEntry : ((Map<?, ?>) e.getValue()).entrySet()) {
                            try {
                                int qId = Integer.parseInt(String.valueOf(qEntry.getKey()));
                                if (qEntry.getValue() != null) {
                                    ansMap.put(qId, String.valueOf(qEntry.getValue()));
                                }
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                    attemptAnswers.put(attemptId, ansMap);
                } catch (NumberFormatException ignored) {}
            }
        }
    }

    private Map<String, Object> questionToMap(Question q) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("questionId", q.getQuestionId());
        m.put("subject", q.getSubject());
        m.put("questionText", q.getQuestionText());
        m.put("optionA", q.getOptionA());
        m.put("optionB", q.getOptionB());
        m.put("optionC", q.getOptionC());
        m.put("optionD", q.getOptionD());
        m.put("correctOption", q.getCorrectOption());
        m.put("marks", q.getMarks());
        return m;
    }

    private Question mapToQuestion(Map<String, Object> m) {
        return new Question(
                JsonUtil.asInt(m, "questionId", nextQuestionId()),
                JsonUtil.asString(m, "subject"),
                JsonUtil.asString(m, "questionText"),
                JsonUtil.asString(m, "optionA"),
                JsonUtil.asString(m, "optionB"),
                JsonUtil.asString(m, "optionC"),
                JsonUtil.asString(m, "optionD"),
                JsonUtil.asString(m, "correctOption"),
                JsonUtil.asDouble(m, "marks", 10.0)
        );
    }

    private static Map<String, Object> toStringMap(Map<?, ?> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> e : raw.entrySet()) {
            out.put(String.valueOf(e.getKey()), e.getValue());
        }
        return out;
    }

    private static long asLong(Map<String, Object> map, String key, long defaultValue) {
        Object val = map != null ? map.get(key) : null;
        if (val instanceof Number) return ((Number) val).longValue();
        if (val instanceof String) {
            try { return Long.parseLong(((String) val).trim()); } catch (NumberFormatException ignored) {}
        }
        return defaultValue;
    }
}
