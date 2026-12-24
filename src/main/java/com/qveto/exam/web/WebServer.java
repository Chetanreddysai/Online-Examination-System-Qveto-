package com.qveto.exam.web;

import com.qveto.exam.model.*;
import com.qveto.exam.service.AuthService;
import com.qveto.exam.service.ExamService;
import com.qveto.exam.util.AppConstants;
import com.qveto.exam.util.DBConnection;
import com.qveto.exam.util.SessionManager;
import com.qveto.exam.validation.ValidationResult;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Embedded Java 21 HTTP Web Server serving the Qveto Online Examination System
 * single-page web application and JSON REST endpoints backed by AuthService and ExamService.
 */
public class WebServer {

    private static final String SESSION_COOKIE = "QVETO_SESSION";

    private final AuthService authService;
    private final ExamService examService;
    private final HttpServer server;
    private final int port;

    private final Map<String, User> webSessions = new ConcurrentHashMap<>();
    private final Map<Integer, ExamAttempt> activeAttempts = new ConcurrentHashMap<>();
    private final Map<Integer, Map<Integer, String>> attemptSelections = new ConcurrentHashMap<>();

    public WebServer(int requestedPort) throws IOException {
        this(requestedPort, new AuthService(), new ExamService());
    }

    public WebServer(int requestedPort, AuthService authService, ExamService examService) throws IOException {
        this.authService = authService;
        this.examService = examService;
        this.server = HttpServer.create(new InetSocketAddress(requestedPort), 0);
        this.port = this.server.getAddress().getPort();
        this.server.setExecutor(Executors.newCachedThreadPool());
        registerRoutes();
    }

    private void registerRoutes() {
        server.createContext("/api/", this::handleApi);
        server.createContext("/", this::handleStatic);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int getPort() {
        return port;
    }

    public String getBaseUrl() {
        return "http://localhost:" + port;
    }

    private void handleStatic(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405, Map.of("error", "Method not allowed"));
            return;
        }

        String rawPath = exchange.getRequestURI().getPath();
        String relPath = ("/".equals(rawPath) || rawPath.isEmpty()) ? "index.html" : rawPath.substring(1);
        if (relPath.contains("..")) {
            sendText(exchange, 403, "text/plain", "Forbidden");
            return;
        }

        byte[] content = loadWebResource(relPath);
        if (content == null) {
            // Fallback to index.html for unknown SPA paths without extension
            if (!relPath.contains(".")) {
                content = loadWebResource("index.html");
                relPath = "index.html";
            }
        }

        if (content == null) {
            sendText(exchange, 404, "text/plain", "Resource not found: " + relPath);
            return;
        }

        String contentType = getContentType(relPath);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(content);
        }
    }

    private byte[] loadWebResource(String relativePath) throws IOException {
        // 1. Check classpath (/web/...)
        try (InputStream is = WebServer.class.getResourceAsStream("/web/" + relativePath)) {
            if (is != null) {
                return is.readAllBytes();
            }
        }
        // 2. Fallback to project workspace path (src/main/resources/web/...)
        Path fsPath = Paths.get("src", "main", "resources", "web", relativePath).normalize();
        if (Files.exists(fsPath) && Files.isRegularFile(fsPath)) {
            return Files.readAllBytes(fsPath);
        }
        return null;
    }

    private void handleApi(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String path = exchange.getRequestURI().getPath();

        try {
            // Health
            if ("GET".equals(method) && "/api/health".equals(path)) {
                sendJson(exchange, 200, Map.of(
                        "ok", true,
                        "dbConnected", DBConnection.isDatabaseConnected(),
                        "version", AppConstants.APP_VERSION
                ));
                return;
            }

            // Auth routes
            if ("POST".equals(method) && "/api/auth/login".equals(path)) {
                handleLogin(exchange);
                return;
            }
            if ("POST".equals(method) && "/api/auth/register".equals(path)) {
                handleRegister(exchange);
                return;
            }
            if ("POST".equals(method) && "/api/auth/logout".equals(path)) {
                handleLogout(exchange);
                return;
            }
            if ("GET".equals(method) && "/api/auth/me".equals(path)) {
                User user = getAuthenticatedUser(exchange);
                if (user == null) {
                    sendJson(exchange, 401, Map.of("error", "Not authenticated"));
                    return;
                }
                sendJson(exchange, 200, Map.of("user", userToMap(user)));
                return;
            }

            // Protected routes require valid session user
            User currentUser = getAuthenticatedUser(exchange);
            if (currentUser == null) {
                sendJson(exchange, 401, Map.of("error", "Authentication required. Please sign in."));
                return;
            }
            SessionManager.setCurrentUser(currentUser);

            // Profile routes
            if ("POST".equals(method) && "/api/profile/update".equals(path)) {
                handleUpdateProfile(exchange, currentUser);
                return;
            }
            if ("POST".equals(method) && "/api/profile/password".equals(path)) {
                handleUpdatePassword(exchange, currentUser);
                return;
            }

            // Exams catalog & CRUD
            if ("GET".equals(method) && "/api/exams".equals(path)) {
                handleListExams(exchange, currentUser);
                return;
            }
            if ("POST".equals(method) && "/api/exams".equals(path)) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                handleCreateExam(exchange);
                return;
            }
            if ("PUT".equals(method) && path.matches("^/api/exams/\\d+$")) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                int examId = extractId(path, 3);
                handleUpdateExam(exchange, examId);
                return;
            }
            if ("DELETE".equals(method) && path.matches("^/api/exams/\\d+$")) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                int examId = extractId(path, 3);
                handleDeleteExam(exchange, examId);
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/exams/\\d+/toggle$")) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                int examId = extractId(path, 3);
                boolean toggled = examService.toggleExamStatus(examId);
                sendJson(exchange, toggled ? 200 : 404, Map.of("ok", toggled));
                return;
            }
            if ("GET".equals(method) && path.matches("^/api/exams/\\d+/questions$")) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                int examId = extractId(path, 3);
                handleGetExamQuestions(exchange, examId);
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/exams/\\d+/questions$")) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                int examId = extractId(path, 3);
                handleLinkQuestionToExam(exchange, examId);
                return;
            }
            if ("DELETE".equals(method) && path.matches("^/api/exams/\\d+/questions/\\d+$")) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                int examId = extractId(path, 3);
                int questionId = extractId(path, 5);
                handleUnlinkQuestionFromExam(exchange, examId, questionId);
                return;
            }

            // Question Bank routes (Admin)
            if ("GET".equals(method) && "/api/questions".equals(path)) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                handleListQuestions(exchange);
                return;
            }
            if ("POST".equals(method) && "/api/questions".equals(path)) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                handleAddQuestion(exchange);
                return;
            }
            if ("PUT".equals(method) && path.matches("^/api/questions/\\d+$")) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                int questionId = extractId(path, 3);
                handleUpdateQuestion(exchange, questionId);
                return;
            }
            if ("DELETE".equals(method) && path.matches("^/api/questions/\\d+$")) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                int questionId = extractId(path, 3);
                handleDeleteQuestion(exchange, questionId);
                return;
            }

            // Attempt lifecycle routes
            if ("POST".equals(method) && "/api/attempts/start".equals(path)) {
                handleStartAttempt(exchange, currentUser);
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/attempts/\\d+/answer$")) {
                int attemptId = extractId(path, 3);
                handleRecordAnswer(exchange, currentUser, attemptId);
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/attempts/\\d+/abandon$")) {
                int attemptId = extractId(path, 3);
                handleAbandonAttempt(exchange, currentUser, attemptId);
                return;
            }
            if ("POST".equals(method) && path.matches("^/api/attempts/\\d+/submit$")) {
                int attemptId = extractId(path, 3);
                handleSubmitAttempt(exchange, currentUser, attemptId);
                return;
            }
            if ("GET".equals(method) && path.matches("^/api/attempts/\\d+/review$")) {
                int attemptId = extractId(path, 3);
                handleAttemptReview(exchange, currentUser, attemptId);
                return;
            }

            // Student History
            if ("GET".equals(method) && "/api/history".equals(path)) {
                List<ExamResult> history = examService.getStudentHistory(currentUser.getUserId());
                List<Map<String, Object>> list = new ArrayList<>();
                for (ExamResult r : history) {
                    list.add(resultToMap(r));
                }
                sendJson(exchange, 200, Map.of("history", list));
                return;
            }

            // Admin Results & CSV Export
            if ("GET".equals(method) && "/api/admin/results".equals(path)) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                List<ExamResult> all = examService.getAllCandidateResults();
                List<Map<String, Object>> list = new ArrayList<>();
                for (ExamResult r : all) {
                    list.add(resultToMap(r));
                }
                sendJson(exchange, 200, Map.of("results", list));
                return;
            }
            if ("GET".equals(method) && "/api/admin/students".equals(path)) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                handleListAdminStudents(exchange);
                return;
            }
            if ("GET".equals(method) && "/api/admin/results/export".equals(path)) {
                if (currentUser.getRole() != Role.ADMIN) {
                    sendJson(exchange, 403, Map.of("error", "Administrator privileges required."));
                    return;
                }
                handleExportCsv(exchange);
                return;
            }

            sendJson(exchange, 404, Map.of("error", "Endpoint not found: " + path));
        } catch (IllegalArgumentException badReq) {
            sendJson(exchange, 400, Map.of("error", badReq.getMessage()));
        } catch (Exception ex) {
            ex.printStackTrace();
            sendJson(exchange, 500, Map.of("error", "Internal server error: " + ex.getMessage()));
        }
    }

    private void handleLogin(HttpExchange exchange) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        String email = JsonUtil.asString(body, "email");
        String password = JsonUtil.asString(body, "password");

        if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
            sendJson(exchange, 400, Map.of("error", "Email and password are required."));
            return;
        }

        User user = authService.login(email, password);
        if (user == null) {
            sendJson(exchange, 401, Map.of("error", "Invalid email or password. Please try again."));
            return;
        }

        String token = UUID.randomUUID().toString();
        webSessions.put(token, user);

        exchange.getResponseHeaders().add("Set-Cookie", SESSION_COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Lax");
        sendJson(exchange, 200, Map.of(
                "token", token,
                "user", userToMap(user),
                "dbConnected", DBConnection.isDatabaseConnected()
        ));
    }

    private void handleRegister(HttpExchange exchange) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        String fullName = JsonUtil.asString(body, "fullName");
        String email = JsonUtil.asString(body, "email");
        String password = JsonUtil.asString(body, "password");
        String confirmPassword = JsonUtil.asString(body, "confirmPassword");
        String phone = JsonUtil.asString(body, "phone");

        ValidationResult result = authService.register(fullName, email, password, confirmPassword, phone);
        if (!result.isValid()) {
            sendJson(exchange, 400, Map.of("error", result.getFirstError()));
            return;
        }
        sendJson(exchange, 201, Map.of("ok", true, "message", "Student account created successfully."));
    }

    private void handleLogout(HttpExchange exchange) throws IOException {
        String token = extractSessionToken(exchange);
        if (token != null) {
            webSessions.remove(token);
        }
        authService.logout();
        exchange.getResponseHeaders().add("Set-Cookie", SESSION_COOKIE + "=; Path=/; Max-Age=0; HttpOnly");
        sendJson(exchange, 200, Map.of("ok", true));
    }

    private void handleUpdateProfile(HttpExchange exchange, User currentUser) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        String fullName = JsonUtil.asString(body, "fullName");
        String phone = JsonUtil.asString(body, "phone");

        ValidationResult res = authService.updateProfile(currentUser.getUserId(), fullName, phone);
        if (!res.isValid()) {
            sendJson(exchange, 400, Map.of("error", res.getFirstError()));
            return;
        }
        sendJson(exchange, 200, Map.of("ok", true, "user", userToMap(currentUser)));
    }

    private void handleUpdatePassword(HttpExchange exchange, User currentUser) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        String oldPass = JsonUtil.asString(body, "oldPassword");
        String newPass = JsonUtil.asString(body, "newPassword");
        String confirmPass = JsonUtil.asString(body, "confirmPassword");

        ValidationResult res = authService.updatePassword(currentUser.getUserId(), oldPass, newPass, confirmPass);
        if (!res.isValid()) {
            sendJson(exchange, 400, Map.of("error", res.getFirstError()));
            return;
        }
        sendJson(exchange, 200, Map.of("ok", true, "message", "Password updated successfully."));
    }

    private void handleListExams(HttpExchange exchange, User currentUser) throws IOException {
        List<Exam> exams = currentUser.getRole() == Role.ADMIN
                ? examService.getAllExams()
                : examService.getAvailableExams();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Exam ex : exams) {
            if (currentUser.getRole() == Role.ADMIN || ex.isActive()) {
                out.add(examToMap(ex));
            }
        }
        sendJson(exchange, 200, Map.of("exams", out));
    }

    private void handleCreateExam(HttpExchange exchange) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        Exam exam = new Exam();
        populateExamFromJson(exam, body, true);

        ValidationResult res = examService.createExam(exam);
        if (!res.isValid()) {
            sendJson(exchange, 400, Map.of("error", res.getFirstError()));
            return;
        }
        sendJson(exchange, 201, Map.of("ok", true, "exam", examToMap(exam)));
    }

    private void handleUpdateExam(HttpExchange exchange, int examId) throws IOException {
        Exam existing = findExamById(examId);
        if (existing == null) {
            sendJson(exchange, 404, Map.of("error", "Examination not found."));
            return;
        }
        Map<String, Object> body = readJsonBody(exchange);
        Exam updated = new Exam();
        updated.setExamId(examId);
        populateExamFromJson(updated, body, existing.isActive());

        ValidationResult res = examService.updateExam(updated);
        if (!res.isValid()) {
            sendJson(exchange, 400, Map.of("error", res.getFirstError()));
            return;
        }
        sendJson(exchange, 200, Map.of("ok", true, "exam", examToMap(updated)));
    }

    private void handleDeleteExam(HttpExchange exchange, int examId) throws IOException {
        ValidationResult res = examService.deleteExam(examId);
        if (!res.isValid()) {
            sendJson(exchange, 404, Map.of("error", res.getFirstError()));
            return;
        }
        sendJson(exchange, 200, Map.of("ok", true));
    }

    private void handleDeleteQuestion(HttpExchange exchange, int questionId) throws IOException {
        ValidationResult res = examService.deleteQuestionFromBank(questionId);
        if (!res.isValid()) {
            sendJson(exchange, 404, Map.of("error", res.getFirstError()));
            return;
        }
        sendJson(exchange, 200, Map.of("ok", true));
    }

    private void populateExamFromJson(Exam exam, Map<String, Object> body, boolean defaultActive) {
        exam.setTitle(JsonUtil.asString(body, "title"));
        exam.setDescription(JsonUtil.asString(body, "description"));
        exam.setDurationMinutes(JsonUtil.asInt(body, "durationMinutes", 30));
        exam.setTotalQuestions(JsonUtil.asInt(body, "totalQuestions", 10));
        exam.setTotalMarks(JsonUtil.asDouble(body, "totalMarks", 100.0));
        exam.setPassingPercentage(JsonUtil.asDouble(body, "passingPercentage", 50.0));
        exam.setActive(JsonUtil.asBoolean(body, "active", defaultActive));
    }

    private void handleListQuestions(HttpExchange exchange) throws IOException {
        List<Question> questions = examService.getAllQuestionBank();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Question q : questions) {
            out.add(questionToMap(q, true));
        }
        sendJson(exchange, 200, Map.of("questions", out));
    }

    private void handleAddQuestion(HttpExchange exchange) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        Question q = new Question();
        populateQuestionFromJson(q, body);

        int targetExamId = JsonUtil.asInt(body, "examId", 0);
        ValidationResult res = examService.addQuestionToBank(q, targetExamId > 0 ? targetExamId : null);
        if (!res.isValid()) {
            sendJson(exchange, 400, Map.of("error", res.getFirstError()));
            return;
        }
        sendJson(exchange, 201, Map.of("ok", true, "question", questionToMap(q, true)));
    }

    private void handleUpdateQuestion(HttpExchange exchange, int questionId) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        Question updated = new Question();
        updated.setQuestionId(questionId);
        populateQuestionFromJson(updated, body);

        ValidationResult res = examService.updateQuestionInBank(updated);
        if (!res.isValid()) {
            int code = res.getFirstError().contains("not found") ? 404 : 400;
            sendJson(exchange, code, Map.of("error", res.getFirstError()));
            return;
        }
        sendJson(exchange, 200, Map.of("ok", true, "question", questionToMap(updated, true)));
    }

    private void populateQuestionFromJson(Question q, Map<String, Object> body) {
        q.setSubject(JsonUtil.asString(body, "subject"));
        q.setQuestionText(JsonUtil.asString(body, "questionText"));
        q.setOptionA(JsonUtil.asString(body, "optionA"));
        q.setOptionB(JsonUtil.asString(body, "optionB"));
        q.setOptionC(JsonUtil.asString(body, "optionC"));
        q.setOptionD(JsonUtil.asString(body, "optionD"));
        String correct = JsonUtil.asString(body, "correctOption");
        q.setCorrectOption(correct != null ? correct.trim().toUpperCase() : "A");
        q.setMarks(JsonUtil.asDouble(body, "marks", 10.0));
    }

    private void handleGetExamQuestions(HttpExchange exchange, int examId) throws IOException {
        Exam exam = findExamById(examId);
        if (exam == null) {
            sendJson(exchange, 404, Map.of("error", "Examination not found."));
            return;
        }
        List<Question> questions = examService.getQuestionsForExam(examId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Question q : questions) {
            out.add(questionToMap(q, true));
        }
        sendJson(exchange, 200, Map.of("exam", examToMap(exam), "questions", out));
    }

    private void handleLinkQuestionToExam(HttpExchange exchange, int examId) throws IOException {
        Exam exam = findExamById(examId);
        if (exam == null) {
            sendJson(exchange, 404, Map.of("error", "Examination not found."));
            return;
        }
        Map<String, Object> body = readJsonBody(exchange);
        int questionId = JsonUtil.asInt(body, "questionId", 0);
        ValidationResult res = examService.linkExistingQuestionToExam(examId, questionId);
        if (!res.isValid()) {
            sendJson(exchange, 400, Map.of("error", res.getFirstError()));
            return;
        }
        List<Question> updated = examService.getQuestionsForExam(examId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Question q : updated) {
            out.add(questionToMap(q, true));
        }
        sendJson(exchange, 200, Map.of(
                "ok", true,
                "linkedQuestionCount", out.size(),
                "questions", out
        ));
    }

    private void handleUnlinkQuestionFromExam(HttpExchange exchange, int examId, int questionId) throws IOException {
        Exam exam = findExamById(examId);
        if (exam == null) {
            sendJson(exchange, 404, Map.of("error", "Examination not found."));
            return;
        }
        ValidationResult res = examService.unlinkQuestionFromExam(examId, questionId);
        if (!res.isValid()) {
            sendJson(exchange, 400, Map.of("error", res.getFirstError()));
            return;
        }
        List<Question> updated = examService.getQuestionsForExam(examId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Question q : updated) {
            out.add(questionToMap(q, true));
        }
        sendJson(exchange, 200, Map.of(
                "ok", true,
                "linkedQuestionCount", out.size(),
                "questions", out
        ));
    }

    private void handleStartAttempt(HttpExchange exchange, User currentUser) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        int examId = JsonUtil.asInt(body, "examId", 0);
        Exam targetExam = findExamById(examId);
        if (targetExam == null) {
            sendJson(exchange, 404, Map.of("error", "Examination not found."));
            return;
        }
        if (!targetExam.isActive() && currentUser.getRole() != Role.ADMIN) {
            sendJson(exchange, 403, Map.of("error", "This examination is currently inactive."));
            return;
        }
        List<Question> questions = examService.getQuestionsForExam(examId);
        if (questions == null || questions.isEmpty()) {
            sendJson(exchange, 400, Map.of("error", "No questions are currently mapped to this examination."));
            return;
        }

        ExamAttempt attempt = examService.startAttempt(currentUser.getUserId(), examId);
        activeAttempts.put(attempt.getAttemptId(), attempt);
        attemptSelections.computeIfAbsent(attempt.getAttemptId(), k -> new ConcurrentHashMap<>());

        Map<Integer, String> existingAnswers = examService.getAnswersForAttempt(attempt.getAttemptId());
        if (existingAnswers != null && !existingAnswers.isEmpty()) {
            attemptSelections.get(attempt.getAttemptId()).putAll(existingAnswers);
        }

        List<Map<String, Object>> sanitizedQuestions = new ArrayList<>();
        for (Question q : questions) {
            // Never leak answer key during active test!
            sanitizedQuestions.add(questionToMap(q, false));
        }

        Map<String, String> savedMap = new LinkedHashMap<>();
        for (Map.Entry<Integer, String> e : attemptSelections.get(attempt.getAttemptId()).entrySet()) {
            savedMap.put(String.valueOf(e.getKey()), e.getValue());
        }

        sendJson(exchange, 200, Map.of(
                "attemptId", attempt.getAttemptId(),
                "exam", examToMap(targetExam),
                "questions", sanitizedQuestions,
                "savedAnswers", savedMap
        ));
    }

    private boolean requireEditableAttempt(HttpExchange exchange, User currentUser, int attemptId) throws IOException {
        for (ExamResult r : examService.getAllCandidateResults()) {
            if (r.getAttemptId() == attemptId) {
                sendJson(exchange, 409, Map.of("error", "This assessment attempt has already been submitted and locked."));
                return false;
            }
        }
        ExamAttempt active = activeAttempts.get(attemptId);
        if (active != null && active.getUserId() != currentUser.getUserId() && currentUser.getRole() != Role.ADMIN) {
            sendJson(exchange, 403, Map.of("error", "You are not authorized to access this assessment attempt."));
            return false;
        }
        return true;
    }

    private void handleRecordAnswer(HttpExchange exchange, User currentUser, int attemptId) throws IOException {
        if (!requireEditableAttempt(exchange, currentUser, attemptId)) {
            return;
        }
        Map<String, Object> body = readJsonBody(exchange);
        int questionId = JsonUtil.asInt(body, "questionId", 0);
        String selectedOption = JsonUtil.asString(body, "selectedOption");

        boolean ok = examService.recordAnswer(attemptId, questionId, selectedOption);
        Map<Integer, String> selections = attemptSelections.computeIfAbsent(attemptId, k -> new ConcurrentHashMap<>());
        if (selectedOption != null && !selectedOption.trim().isEmpty()) {
            selections.put(questionId, selectedOption.trim().toUpperCase());
        } else {
            selections.remove(questionId);
        }
        sendJson(exchange, 200, Map.of("ok", ok));
    }

    private void handleAbandonAttempt(HttpExchange exchange, User currentUser, int attemptId) throws IOException {
        if (!requireEditableAttempt(exchange, currentUser, attemptId)) {
            return;
        }
        boolean ok = examService.abandonAttempt(attemptId);
        activeAttempts.remove(attemptId);
        sendJson(exchange, 200, Map.of("ok", ok));
    }

    @SuppressWarnings("unchecked")
    private void handleSubmitAttempt(HttpExchange exchange, User currentUser, int attemptId) throws IOException {
        if (!requireEditableAttempt(exchange, currentUser, attemptId)) {
            return;
        }
        Map<String, Object> body = readJsonBody(exchange);
        int examId = JsonUtil.asInt(body, "examId", 0);
        if (examId <= 0 && activeAttempts.containsKey(attemptId)) {
            examId = activeAttempts.get(attemptId).getExamId();
        }
        Exam exam = findExamById(examId);
        if (exam == null) {
            sendJson(exchange, 404, Map.of("error", "Examination not found for submission."));
            return;
        }

        List<Question> questions = examService.getQuestionsForExam(exam.getExamId());
        Map<Integer, String> selectedAnswers = new HashMap<>(attemptSelections.getOrDefault(attemptId, Collections.emptyMap()));

        Object rawAnswers = body.get("answers");
        if (rawAnswers instanceof Map<?, ?>) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) rawAnswers).entrySet()) {
                try {
                    int qId = Integer.parseInt(String.valueOf(entry.getKey()));
                    String opt = entry.getValue() != null ? String.valueOf(entry.getValue()).trim().toUpperCase() : null;
                    if (opt != null && !opt.isEmpty()) {
                        selectedAnswers.put(qId, opt);
                    }
                } catch (NumberFormatException ignored) {}
            }
        }

        String rawSubType = JsonUtil.asString(body, "submissionType");
        SubmissionType submissionType = "AUTO_TIMEOUT".equalsIgnoreCase(rawSubType)
                ? SubmissionType.AUTO_TIMEOUT : SubmissionType.MANUAL;

        ExamResult result = examService.gradeAttempt(
                attemptId, currentUser.getUserId(), exam, questions, selectedAnswers, submissionType
        );
        result.setStudentName(currentUser.getFullName());
        activeAttempts.remove(attemptId);

        List<Map<String, Object>> reviewedQuestions = new ArrayList<>();
        for (Question q : questions) {
            reviewedQuestions.add(questionToMap(q, true));
        }

        Map<String, String> selectedOut = new LinkedHashMap<>();
        for (Map.Entry<Integer, String> e : selectedAnswers.entrySet()) {
            selectedOut.put(String.valueOf(e.getKey()), e.getValue());
        }

        sendJson(exchange, 200, Map.of(
                "result", resultToMap(result),
                "exam", examToMap(exam),
                "questions", reviewedQuestions,
                "selectedAnswers", selectedOut
        ));
    }

    private void handleAttemptReview(HttpExchange exchange, User currentUser, int attemptId) throws IOException {
        ExamResult targetResult = null;
        for (ExamResult r : examService.getAllCandidateResults()) {
            if (r.getAttemptId() == attemptId) {
                targetResult = r;
                break;
            }
        }

        if (targetResult == null) {
            sendJson(exchange, 404, Map.of("error", "Submitted attempt result not found. Answer keys cannot be viewed for unsubmitted attempts."));
            return;
        }

        if (currentUser.getRole() != Role.ADMIN && targetResult.getUserId() != currentUser.getUserId()) {
            sendJson(exchange, 403, Map.of("error", "You are not authorized to view another candidate's submission."));
            return;
        }

        int examId = targetResult.getExamId();
        Exam exam = findExamById(examId);
        List<Question> questions = examService.getQuestionsForExam(examId);
        Map<Integer, String> savedAnswers = examService.getAnswersForAttempt(attemptId);
        if ((savedAnswers == null || savedAnswers.isEmpty()) && attemptSelections.containsKey(attemptId)) {
            savedAnswers = attemptSelections.get(attemptId);
        }

        List<Map<String, Object>> qOut = new ArrayList<>();
        for (Question q : questions) {
            qOut.add(questionToMap(q, true));
        }

        Map<String, String> ansOut = new LinkedHashMap<>();
        if (savedAnswers != null) {
            for (Map.Entry<Integer, String> e : savedAnswers.entrySet()) {
                ansOut.put(String.valueOf(e.getKey()), e.getValue());
            }
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("result", resultToMap(targetResult));
        payload.put("exam", exam != null ? examToMap(exam) : null);
        payload.put("questions", qOut);
        payload.put("selectedAnswers", ansOut);
        sendJson(exchange, 200, payload);
    }

    private void handleListAdminStudents(HttpExchange exchange) throws IOException {
        List<User> students = authService.getAllStudents();
        List<ExamResult> allResults = examService.getAllCandidateResults();

        Map<Integer, List<ExamResult>> resultsByUser = new HashMap<>();
        for (ExamResult r : allResults) {
            resultsByUser.computeIfAbsent(r.getUserId(), k -> new ArrayList<>()).add(r);
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (User s : students) {
            Map<String, Object> item = userToMap(s);
            List<ExamResult> userResults = resultsByUser.getOrDefault(s.getUserId(), Collections.emptyList());
            int attempts = userResults.size();
            int passed = 0;
            double sumPct = 0.0;
            double bestPct = 0.0;
            for (ExamResult r : userResults) {
                if (r.isPassed()) passed++;
                sumPct += r.getPercentage();
                if (r.getPercentage() > bestPct) bestPct = r.getPercentage();
            }
            item.put("attemptsCount", attempts);
            item.put("passedCount", passed);
            item.put("averagePercentage", attempts > 0 ? Math.round((sumPct / attempts) * 10.0) / 10.0 : 0.0);
            item.put("highestPercentage", attempts > 0 ? Math.round(bestPct * 10.0) / 10.0 : 0.0);
            out.add(item);
        }
        sendJson(exchange, 200, Map.of("students", out));
    }

    private void handleExportCsv(HttpExchange exchange) throws IOException {
        Map<String, String> params = parseQueryParams(exchange.getRequestURI().getRawQuery());
        String examFilter = params.getOrDefault("exam", "All Examinations");
        String outcomeFilter = params.getOrDefault("outcome", "All Outcomes");
        String bracketFilter = params.getOrDefault("bracket", "All Scores");
        String query = params.getOrDefault("q", "").trim().toLowerCase();

        List<ExamResult> filtered = new ArrayList<>();
        for (ExamResult r : examService.getAllCandidateResults()) {
            if (!"All Examinations".equals(examFilter)
                    && (r.getExamTitle() == null || !r.getExamTitle().equalsIgnoreCase(examFilter))) {
                continue;
            }
            if (outcomeFilter.contains("Passed") && !r.isPassed()) continue;
            if (outcomeFilter.contains("Failed") && r.isPassed()) continue;

            double pct = r.getPercentage();
            if (bracketFilter.contains("Distinction") && pct < 80.0) continue;
            if (bracketFilter.contains("Merit") && (pct < 50.0 || pct >= 80.0)) continue;
            if (bracketFilter.contains("Needs Attention") && pct >= 50.0) continue;

            if (!query.isEmpty()) {
                boolean nameMatch = r.getStudentName() != null && r.getStudentName().toLowerCase().contains(query);
                boolean examMatch = r.getExamTitle() != null && r.getExamTitle().toLowerCase().contains(query);
                boolean idMatch = String.valueOf(r.getResultId()).contains(query);
                if (!nameMatch && !examMatch && !idMatch) continue;
            }
            filtered.add(r);
        }

        File temp = File.createTempFile("qveto_export_", ".csv");
        temp.deleteOnExit();
        examService.exportResultsToCSV(temp, filtered);
        byte[] csvBytes = Files.readAllBytes(temp.toPath());
        temp.delete();

        exchange.getResponseHeaders().set("Content-Type", "text/csv; charset=UTF-8");
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"candidate_assessment_results.csv\"");
        exchange.sendResponseHeaders(200, csvBytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(csvBytes);
        }
    }

    private Exam findExamById(int examId) {
        for (Exam ex : examService.getAllExams()) {
            if (ex.getExamId() == examId) {
                return ex;
            }
        }
        return null;
    }

    private User getAuthenticatedUser(HttpExchange exchange) {
        String token = extractSessionToken(exchange);
        return token != null ? webSessions.get(token) : null;
    }

    private String extractSessionToken(HttpExchange exchange) {
        Headers headers = exchange.getRequestHeaders();
        String headerToken = headers.getFirst("X-Session-Token");
        if (headerToken != null && !headerToken.trim().isEmpty()) {
            return headerToken.trim();
        }
        List<String> cookies = headers.get("Cookie");
        if (cookies != null) {
            for (String header : cookies) {
                for (String pair : header.split(";")) {
                    String[] kv = pair.trim().split("=", 2);
                    if (kv.length == 2 && SESSION_COOKIE.equals(kv[0].trim())) {
                        return kv[1].trim();
                    }
                }
            }
        }
        return null;
    }

    private int extractId(String path, int segmentIndex) {
        String[] parts = path.split("/");
        return Integer.parseInt(parts[segmentIndex]);
    }

    private Map<String, Object> readJsonBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            return JsonUtil.parseObject(raw);
        }
    }

    private Map<String, String> parseQueryParams(String rawQuery) {
        Map<String, String> params = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) return params;
        for (String pair : rawQuery.split("&")) {
            String[] kv = pair.split("=", 2);
            String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String v = kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
            params.put(k, v);
        }
        return params;
    }

    private void sendJson(HttpExchange exchange, int statusCode, Object payload) throws IOException {
        byte[] bytes = JsonUtil.stringify(payload).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void sendText(HttpExchange exchange, int statusCode, String contentType, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String getContentType(String path) {
        if (path.endsWith(".html")) return "text/html; charset=UTF-8";
        if (path.endsWith(".css")) return "text/css; charset=UTF-8";
        if (path.endsWith(".js")) return "application/javascript; charset=UTF-8";
        if (path.endsWith(".json")) return "application/json; charset=UTF-8";
        if (path.endsWith(".svg")) return "image/svg+xml";
        if (path.endsWith(".png")) return "image/png";
        return "application/octet-stream";
    }

    private static Map<String, Object> userToMap(User u) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("userId", u.getUserId());
        map.put("fullName", u.getFullName());
        map.put("email", u.getEmail());
        map.put("role", u.getRole() != null ? u.getRole().name() : "STUDENT");
        map.put("phone", u.getPhone() != null ? u.getPhone() : "");
        return map;
    }

    private Map<String, Object> examToMap(Exam e) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("examId", e.getExamId());
        map.put("title", e.getTitle());
        map.put("description", e.getDescription() != null ? e.getDescription() : "");
        map.put("durationMinutes", e.getDurationMinutes());
        map.put("totalQuestions", e.getTotalQuestions());
        map.put("linkedQuestionCount", examService.getQuestionsForExam(e.getExamId()).size());
        map.put("totalMarks", e.getTotalMarks());
        map.put("passingPercentage", e.getPassingPercentage());
        map.put("active", e.isActive());
        return map;
    }

    private static Map<String, Object> questionToMap(Question q, boolean includeCorrectOption) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("questionId", q.getQuestionId());
        map.put("subject", q.getSubject());
        map.put("questionText", q.getQuestionText());
        map.put("optionA", q.getOptionA());
        map.put("optionB", q.getOptionB());
        map.put("optionC", q.getOptionC());
        map.put("optionD", q.getOptionD());
        if (includeCorrectOption) {
            map.put("correctOption", q.getCorrectOption());
        }
        map.put("marks", q.getMarks());
        return map;
    }

    private static Map<String, Object> resultToMap(ExamResult r) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("resultId", r.getResultId());
        map.put("attemptId", r.getAttemptId());
        map.put("userId", r.getUserId());
        map.put("examId", r.getExamId());
        map.put("examTitle", r.getExamTitle() != null ? r.getExamTitle() : "Assessment #" + r.getExamId());
        map.put("studentName", r.getStudentName() != null ? r.getStudentName() : "Candidate #" + r.getUserId());
        map.put("totalQuestions", r.getTotalQuestions());
        map.put("answeredCount", r.getAnsweredCount());
        map.put("correctCount", r.getCorrectCount());
        map.put("incorrectCount", r.getIncorrectCount());
        map.put("score", r.getScore());
        map.put("totalMarks", r.getTotalMarks());
        map.put("percentage", r.getPercentage());
        map.put("passed", r.isPassed());
        map.put("gradedAt", r.getGradedAt() != null ? r.getGradedAt().toString() : "Recent");
        return map;
    }
}
