package com.qveto.exam;

import com.qveto.exam.web.JsonUtil;
import com.qveto.exam.web.WebServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

/**
 * Integration tests verifying the embedded Java HTTP WebServer,
 * static web asset delivery, role guards, active-exam anti-leak protection,
 * answer persistence, grading, and filtered CSV export endpoints.
 */
public class WebServerTest {

    private final HttpClient client = HttpClient.newHttpClient();

    public void testStaticWebPagesAndHealthEndpoint() throws Exception {
        WebServer server = new WebServer(0);
        server.start();
        try {
            String base = server.getBaseUrl();

            HttpResponse<String> html = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, html.statusCode(), "Root web page should return 200 OK");
            Assert.assertTrue(html.body().contains("Qveto Online Examination System"), "HTML should contain app title");

            HttpResponse<String> css = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/styles.css")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, css.statusCode(), "styles.css should be served with 200 OK");

            HttpResponse<String> js = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/app.js")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, js.statusCode(), "app.js should be served with 200 OK");

            HttpResponse<String> health = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/health")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, health.statusCode(), "/api/health should return 200 OK");
            Map<String, Object> parsed = JsonUtil.parseObject(health.body());
            Assert.assertTrue(JsonUtil.asBoolean(parsed, "ok", false), "Health JSON should report ok=true");
        } finally {
            server.stop();
        }
    }

    public void testAuthAndRoleAccessGuards() throws Exception {
        WebServer server = new WebServer(0);
        server.start();
        try {
            String base = server.getBaseUrl();

            // 1. Unauthenticated protected call rejected
            HttpResponse<String> unauth = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(401, unauth.statusCode(), "Unauthenticated /api/exams request must return 401");

            // 2. Student sign-in
            HttpResponse<String> loginRes = postJson(base + "/api/auth/login",
                    Map.of("email", "student1@qveto.com", "password", "Student@123"), null);
            Assert.assertEquals(200, loginRes.statusCode(), "Demo student login should return 200");
            String studentToken = JsonUtil.asString(JsonUtil.parseObject(loginRes.body()), "token");
            Assert.assertNotNull(studentToken, "Login response must include session token");

            // 3. Student forbidden from Admin-only endpoint
            HttpResponse<String> forbidden = postJson(base + "/api/exams",
                    Map.of("title", "Hack Test"), studentToken);
            Assert.assertEquals(403, forbidden.statusCode(), "Student must receive 403 Forbidden on Admin exam creation");

            // 4. Admin sign-in and Question Bank access
            HttpResponse<String> adminLogin = postJson(base + "/api/auth/login",
                    Map.of("email", "admin@qveto.com", "password", "Admin@123"), null);
            Assert.assertEquals(200, adminLogin.statusCode(), "Demo admin login should return 200");
            String adminToken = JsonUtil.asString(JsonUtil.parseObject(adminLogin.body()), "token");

            HttpResponse<String> qRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/questions"))
                            .header("X-Session-Token", adminToken)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, qRes.statusCode(), "Admin should access Question Bank with 200 OK");
        } finally {
            server.stop();
        }
    }

    @SuppressWarnings("unchecked")
    public void testEndToEndWebExamWorkflowAndCsvExport() throws Exception {
        WebServer server = new WebServer(0);
        server.start();
        try {
            String base = server.getBaseUrl();

            String studentToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "student1@qveto.com", "password", "Student@123"), null).body()),
                    "token");

            // 1. Start attempt on Exam #1 (must NOT expose correctOption during active test)
            HttpResponse<String> startRes = postJson(base + "/api/attempts/start", Map.of("examId", 1), studentToken);
            Assert.assertEquals(200, startRes.statusCode(), "Starting exam #1 should succeed");
            Map<String, Object> startPayload = JsonUtil.parseObject(startRes.body());
            int attemptId = JsonUtil.asInt(startPayload, "attemptId", 0);
            Assert.assertTrue(attemptId > 0, "Attempt ID must be positive");

            List<Object> activeQuestions = (List<Object>) startPayload.get("questions");
            Assert.assertFalse(activeQuestions.isEmpty(), "Active exam must return questions");
            Map<String, Object> firstQ = (Map<String, Object>) activeQuestions.get(0);
            Assert.assertFalse(firstQ.containsKey("correctOption"), "Active exam payload MUST NOT leak correctOption");

            // 2. Record answer & submit attempt
            HttpResponse<String> ansRes = postJson(base + "/api/attempts/" + attemptId + "/answer",
                    Map.of("questionId", 1, "selectedOption", "C"), studentToken);
            Assert.assertEquals(200, ansRes.statusCode(), "Recording answer should return 200");

            HttpResponse<String> submitRes = postJson(base + "/api/attempts/" + attemptId + "/submit",
                    Map.of("examId", 1, "answers", Map.of("1", "C", "2", "B", "3", "B"), "submissionType", "MANUAL"),
                    studentToken);
            Assert.assertEquals(200, submitRes.statusCode(), "Submitting exam should succeed");

            Map<String, Object> submitPayload = JsonUtil.parseObject(submitRes.body());
            Map<String, Object> graded = (Map<String, Object>) submitPayload.get("result");
            Assert.assertTrue(JsonUtil.asBoolean(graded, "passed", false), "30/50 (60% >= 50%) should grade as PASSED");

            List<Object> reviewedQs = (List<Object>) submitPayload.get("questions");
            Map<String, Object> firstReviewed = (Map<String, Object>) reviewedQs.get(0);
            Assert.assertTrue(firstReviewed.containsKey("correctOption"), "Post-submission review payload should include correctOption");

            // 3. Admin filtered CSV export
            String adminToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "admin@qveto.com", "password", "Admin@123"), null).body()),
                    "token");
            HttpResponse<String> csvRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/admin/results/export?outcome=Passed"))
                            .header("X-Session-Token", adminToken)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, csvRes.statusCode(), "Admin CSV export should return 200 OK");
            Assert.assertTrue(csvRes.body().contains("Result ID,Candidate Name"), "CSV export must include header row");
        } finally {
            server.stop();
        }
    }

    @SuppressWarnings("unchecked")
    public void testAdminExamQuestionManagerEndpoints() throws Exception {
        WebServer server = new WebServer(0);
        server.start();
        try {
            String base = server.getBaseUrl();

            String studentToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "student1@qveto.com", "password", "Student@123"), null).body()),
                    "token");
            String adminToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "admin@qveto.com", "password", "Admin@123"), null).body()),
                    "token");

            // Student role guards on exam-questions manager endpoints
            HttpResponse<String> studentGet = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams/1/questions"))
                            .header("X-Session-Token", studentToken)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(403, studentGet.statusCode(), "Student must receive 403 on GET /api/exams/{id}/questions");

            HttpResponse<String> studentPost = postJson(base + "/api/exams/1/questions",
                    Map.of("questionId", 1), studentToken);
            Assert.assertEquals(403, studentPost.statusCode(), "Student must receive 403 on POST /api/exams/{id}/questions");

            // Admin creates a new exam (initially 0 linked questions)
            HttpResponse<String> createExamRes = postJson(base + "/api/exams", Map.of(
                    "title", "Web Question Manager Exam",
                    "description", "Testing exam-question linking endpoint",
                    "durationMinutes", 20,
                    "totalQuestions", 2,
                    "totalMarks", 20.0,
                    "passingPercentage", 50.0,
                    "active", true
            ), adminToken);
            Assert.assertEquals(201, createExamRes.statusCode(), "Admin should create exam");
            Map<String, Object> createdExam = (Map<String, Object>) JsonUtil.parseObject(createExamRes.body()).get("exam");
            int examId = JsonUtil.asInt(createdExam, "examId", 0);
            Assert.assertEquals(0, JsonUtil.asInt(createdExam, "linkedQuestionCount", -1), "Newly created exam starts with 0 linked questions");

            // Create a standalone question in the bank and link it to the exam
            HttpResponse<String> createQRes = postJson(base + "/api/questions", Map.of(
                    "subject", "Web",
                    "questionText", "Which HTTP status code means Forbidden?",
                    "optionA", "401",
                    "optionB", "403",
                    "optionC", "404",
                    "optionD", "500",
                    "correctOption", "B",
                    "marks", 10.0,
                    "examId", 0
            ), adminToken);
            Assert.assertEquals(201, createQRes.statusCode(), "Admin should create standalone question");
            Map<String, Object> createdQ = (Map<String, Object>) JsonUtil.parseObject(createQRes.body()).get("question");
            int qId = JsonUtil.asInt(createdQ, "questionId", 0);

            HttpResponse<String> linkRes = postJson(base + "/api/exams/" + examId + "/questions",
                    Map.of("questionId", qId), adminToken);
            Assert.assertEquals(200, linkRes.statusCode(), "Admin should link existing bank question to exam");
            Map<String, Object> linkPayload = JsonUtil.parseObject(linkRes.body());
            Assert.assertEquals(1, JsonUtil.asInt(linkPayload, "linkedQuestionCount", 0), "Linked count should update to 1");

            HttpResponse<String> getMappedRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams/" + examId + "/questions"))
                            .header("X-Session-Token", adminToken)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, getMappedRes.statusCode(), "GET /api/exams/{id}/questions should succeed for Admin");
            List<Object> mappedList = (List<Object>) JsonUtil.parseObject(getMappedRes.body()).get("questions");
            Assert.assertEquals(1, mappedList.size(), "Mapped question list must contain linked question");

            // Student role guard on DELETE unlink endpoint
            HttpResponse<String> studentDelete = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams/" + examId + "/questions/" + qId))
                            .header("X-Session-Token", studentToken)
                            .DELETE().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(403, studentDelete.statusCode(), "Student must receive 403 on DELETE /api/exams/{id}/questions/{qid}");

            // Admin unlinks question from exam
            HttpResponse<String> unlinkRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams/" + examId + "/questions/" + qId))
                            .header("X-Session-Token", adminToken)
                            .DELETE().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, unlinkRes.statusCode(), "Admin DELETE unlink should return 200 OK");
            Assert.assertEquals(0, JsonUtil.asInt(JsonUtil.parseObject(unlinkRes.body()), "linkedQuestionCount", -1),
                    "Linked count must reset to 0 after unlink");
        } finally {
            server.stop();
        }
    }

    @SuppressWarnings("unchecked")
    public void testAdminUpdateExamAndDeleteQuestionEndpoints() throws Exception {
        WebServer server = new WebServer(0);
        server.start();
        try {
            String base = server.getBaseUrl();

            String studentToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "student1@qveto.com", "password", "Student@123"), null).body()),
                    "token");
            String adminToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "admin@qveto.com", "password", "Admin@123"), null).body()),
                    "token");

            // Role guards: Student must get 403 on PUT /api/exams/{id} and DELETE /api/questions/{id}
            HttpResponse<String> studentPut = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams/1"))
                            .header("Content-Type", "application/json")
                            .header("X-Session-Token", studentToken)
                            .PUT(HttpRequest.BodyPublishers.ofString(JsonUtil.stringify(Map.of("title", "Illegal Edit"))))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(403, studentPut.statusCode(), "Student must receive 403 on PUT /api/exams/{id}");

            HttpResponse<String> studentDelQ = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/questions/1"))
                            .header("X-Session-Token", studentToken)
                            .DELETE().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(403, studentDelQ.statusCode(), "Student must receive 403 on DELETE /api/questions/{id}");

            // Admin creates exam then edits its title and duration
            HttpResponse<String> createRes = postJson(base + "/api/exams", Map.of(
                    "title", "Draft Exam V1",
                    "description", "Before edit",
                    "durationMinutes", 20,
                    "totalQuestions", 5,
                    "totalMarks", 50.0,
                    "passingPercentage", 50.0,
                    "active", true
            ), adminToken);
            Assert.assertEquals(201, createRes.statusCode());
            int examId = JsonUtil.asInt((Map<String, Object>) JsonUtil.parseObject(createRes.body()).get("exam"), "examId", 0);

            HttpResponse<String> updateRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams/" + examId))
                            .header("Content-Type", "application/json")
                            .header("X-Session-Token", adminToken)
                            .PUT(HttpRequest.BodyPublishers.ofString(JsonUtil.stringify(Map.of(
                                    "title", "Draft Exam V2",
                                    "description", "After edit",
                                    "durationMinutes", 40,
                                    "totalQuestions", 8,
                                    "totalMarks", 80.0,
                                    "passingPercentage", 60.0
                            ))))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, updateRes.statusCode(), "Admin PUT /api/exams/{id} should succeed");
            Map<String, Object> updatedExam = (Map<String, Object>) JsonUtil.parseObject(updateRes.body()).get("exam");
            Assert.assertEquals("Draft Exam V2", JsonUtil.asString(updatedExam, "title"), "Updated title must be returned");
            Assert.assertEquals(40, JsonUtil.asInt(updatedExam, "durationMinutes", 0), "Updated duration must be persisted");

            // Create and then delete a question from bank
            HttpResponse<String> createQRes = postJson(base + "/api/questions", Map.of(
                    "subject", "Temp",
                    "questionText", "Delete me question?",
                    "optionA", "Yes",
                    "optionB", "No",
                    "optionC", "Maybe",
                    "optionD", "Never",
                    "correctOption", "A",
                    "marks", 5.0,
                    "examId", examId
            ), adminToken);
            Assert.assertEquals(201, createQRes.statusCode());
            int qId = JsonUtil.asInt((Map<String, Object>) JsonUtil.parseObject(createQRes.body()).get("question"), "questionId", 0);

            HttpResponse<String> delQRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/questions/" + qId))
                            .header("X-Session-Token", adminToken)
                            .DELETE().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, delQRes.statusCode(), "Admin DELETE /api/questions/{id} should return 200 OK");
        } finally {
            server.stop();
        }
    }

    @SuppressWarnings("unchecked")
    public void testAdminUpdateQuestionAndAttemptAbandonEndpoints() throws Exception {
        WebServer server = new WebServer(0);
        server.start();
        try {
            String base = server.getBaseUrl();

            String studentToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "student1@qveto.com", "password", "Student@123"), null).body()),
                    "token");
            String adminToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "admin@qveto.com", "password", "Admin@123"), null).body()),
                    "token");

            // Student role guard on PUT /api/questions/{id}
            HttpResponse<String> studentPutQ = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/questions/1"))
                            .header("Content-Type", "application/json")
                            .header("X-Session-Token", studentToken)
                            .PUT(HttpRequest.BodyPublishers.ofString(JsonUtil.stringify(Map.of("subject", "Hack"))))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(403, studentPutQ.statusCode(), "Student must receive 403 on PUT /api/questions/{id}");

            // Admin creates then edits a question
            HttpResponse<String> createQRes = postJson(base + "/api/questions", Map.of(
                    "subject", "Core Java",
                    "questionText", "Original question prompt?",
                    "optionA", "Alpha",
                    "optionB", "Beta",
                    "optionC", "Gamma",
                    "optionD", "Delta",
                    "correctOption", "A",
                    "marks", 5.0,
                    "examId", 0
            ), adminToken);
            Assert.assertEquals(201, createQRes.statusCode());
            int qId = JsonUtil.asInt((Map<String, Object>) JsonUtil.parseObject(createQRes.body()).get("question"), "questionId", 0);

            HttpResponse<String> updateQRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/questions/" + qId))
                            .header("Content-Type", "application/json")
                            .header("X-Session-Token", adminToken)
                            .PUT(HttpRequest.BodyPublishers.ofString(JsonUtil.stringify(Map.of(
                                    "subject", "Java Concurrency",
                                    "questionText", "Edited question prompt?",
                                    "optionA", "Thread",
                                    "optionB", "Runnable",
                                    "optionC", "Executor",
                                    "optionD", "Future",
                                    "correctOption", "C",
                                    "marks", 12.0
                            ))))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, updateQRes.statusCode(), "Admin PUT /api/questions/{id} should return 200 OK");
            Map<String, Object> updatedQ = (Map<String, Object>) JsonUtil.parseObject(updateQRes.body()).get("question");
            Assert.assertEquals("Java Concurrency", JsonUtil.asString(updatedQ, "subject"));
            Assert.assertEquals("C", JsonUtil.asString(updatedQ, "correctOption"));

            // Student starts exam attempt then abandons it without leaving history entries
            HttpResponse<String> histBeforeRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/history"))
                            .header("X-Session-Token", studentToken)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            int historyBefore = ((List<Object>) JsonUtil.parseObject(histBeforeRes.body()).get("history")).size();

            HttpResponse<String> startRes = postJson(base + "/api/attempts/start", Map.of("examId", 1), studentToken);
            Assert.assertEquals(200, startRes.statusCode());
            int attemptId = JsonUtil.asInt(JsonUtil.parseObject(startRes.body()), "attemptId", 0);

            HttpResponse<String> abandonRes = postJson(base + "/api/attempts/" + attemptId + "/abandon", Map.of(), studentToken);
            Assert.assertEquals(200, abandonRes.statusCode(), "Abandon endpoint must return 200 OK");

            HttpResponse<String> histAfterRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/history"))
                            .header("X-Session-Token", studentToken)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            int historyAfter = ((List<Object>) JsonUtil.parseObject(histAfterRes.body()).get("history")).size();
            Assert.assertEquals(historyBefore, historyAfter, "Abandoned attempt must NOT appear in student Assessment History");
        } finally {
            server.stop();
        }
    }

    @SuppressWarnings("unchecked")
    public void testAdminDeleteExamEndpointAndGuards() throws Exception {
        WebServer server = new WebServer(0);
        server.start();
        try {
            String base = server.getBaseUrl();

            String studentToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "student1@qveto.com", "password", "Student@123"), null).body()),
                    "token");
            String adminToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "admin@qveto.com", "password", "Admin@123"), null).body()),
                    "token");

            // Student role guard
            HttpResponse<String> studentDel = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams/1"))
                            .header("X-Session-Token", studentToken)
                            .DELETE().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(403, studentDel.statusCode(), "Student must receive 403 on DELETE /api/exams/{id}");

            // Admin creates then deletes exam
            HttpResponse<String> createRes = postJson(base + "/api/exams", Map.of(
                    "title", "Temporary Exam To Delete",
                    "description", "Testing DELETE /api/exams/{id}",
                    "durationMinutes", 15,
                    "totalQuestions", 1,
                    "totalMarks", 10.0,
                    "passingPercentage", 50.0,
                    "active", true
            ), adminToken);
            Assert.assertEquals(201, createRes.statusCode());
            int examId = JsonUtil.asInt((Map<String, Object>) JsonUtil.parseObject(createRes.body()).get("exam"), "examId", 0);

            HttpResponse<String> delRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams/" + examId))
                            .header("X-Session-Token", adminToken)
                            .DELETE().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, delRes.statusCode(), "Admin DELETE /api/exams/{id} should return 200 OK");

            HttpResponse<String> delMissingRes = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/exams/" + examId))
                            .header("X-Session-Token", adminToken)
                            .DELETE().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(404, delMissingRes.statusCode(), "Deleting already removed exam must return 404");
        } finally {
            server.stop();
        }
    }

    @SuppressWarnings("unchecked")
    public void testAttemptOwnershipAntiLeakAndDoubleSubmitGuards() throws Exception {
        WebServer server = new WebServer(0);
        server.start();
        try {
            String base = server.getBaseUrl();

            String adminToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "admin@qveto.com", "password", "Admin@123"), null).body()),
                    "token");
            String student1Token = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "student1@qveto.com", "password", "Student@123"), null).body()),
                    "token");

            // Register an independent second student for cross-user ownership checks
            String otherEmail = "peer_" + System.currentTimeMillis() + "@qveto.com";
            Assert.assertEquals(201, postJson(base + "/api/auth/register", Map.of(
                    "fullName", "Peer Student",
                    "email", otherEmail,
                    "password", "PeerPass@123",
                    "confirmPassword", "PeerPass@123",
                    "phone", ""
            ), null).statusCode());
            String student2Token = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", otherEmail, "password", "PeerPass@123"), null).body()),
                    "token");

            // 1. Admin creates inactive exam; student must get 403 when trying to start it
            HttpResponse<String> inactiveCreate = postJson(base + "/api/exams", Map.of(
                    "title", "Inactive Guard Exam",
                    "description", "Should block student start",
                    "durationMinutes", 15,
                    "totalQuestions", 1,
                    "totalMarks", 10.0,
                    "passingPercentage", 50.0,
                    "active", false
            ), adminToken);
            int inactiveExamId = JsonUtil.asInt((Map<String, Object>) JsonUtil.parseObject(inactiveCreate.body()).get("exam"), "examId", 0);
            HttpResponse<String> startInactive = postJson(base + "/api/attempts/start", Map.of("examId", inactiveExamId), student1Token);
            Assert.assertEquals(403, startInactive.statusCode(), "Student must be blocked from starting an inactive exam");

            // 2. Student 1 starts Exam #1; unsubmitted attempt review must be blocked (404, never leaks keys)
            int attemptId = JsonUtil.asInt(JsonUtil.parseObject(
                    postJson(base + "/api/attempts/start", Map.of("examId", 1), student1Token).body()),
                    "attemptId", 0);

            HttpResponse<String> earlyReview = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/attempts/" + attemptId + "/review?examId=1"))
                            .header("X-Session-Token", student1Token)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(404, earlyReview.statusCode(), "Review keys must NOT be exposed before submission");

            // 3. Peer student cannot mutate or submit Student 1's active attempt (403)
            HttpResponse<String> peerAnswer = postJson(base + "/api/attempts/" + attemptId + "/answer",
                    Map.of("questionId", 1, "selectedOption", "A"), student2Token);
            Assert.assertEquals(403, peerAnswer.statusCode(), "Other student must receive 403 mutating another candidate's attempt");

            // 4. Student 1 submits attempt -> duplicate submit returns 409 Conflict
            Assert.assertEquals(200, postJson(base + "/api/attempts/" + attemptId + "/submit",
                    Map.of("examId", 1, "answers", Map.of("1", "C")), student1Token).statusCode());

            HttpResponse<String> duplicateSubmit = postJson(base + "/api/attempts/" + attemptId + "/submit",
                    Map.of("examId", 1, "answers", Map.of("1", "C")), student1Token);
            Assert.assertEquals(409, duplicateSubmit.statusCode(), "Double submission must return 409 Conflict");

            // 5. Peer student cannot view Student 1's graded review (403), but Student 1 & Admin can (200)
            HttpResponse<String> peerReview = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/attempts/" + attemptId + "/review"))
                            .header("X-Session-Token", student2Token)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(403, peerReview.statusCode(), "Peer student must receive 403 viewing another candidate's review");

            HttpResponse<String> ownerReview = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/attempts/" + attemptId + "/review"))
                            .header("X-Session-Token", student1Token)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, ownerReview.statusCode(), "Owner student should retrieve full review with exam metadata");
            Assert.assertNotNull(JsonUtil.parseObject(ownerReview.body()).get("exam"), "Review payload must include exam details for full scorecard view");
        } finally {
            server.stop();
        }
    }

    @SuppressWarnings("unchecked")
    public void testAdminStudentsRosterEndpointAndGuards() throws Exception {
        WebServer server = new WebServer(0);
        server.start();
        try {
            String base = server.getBaseUrl();

            String studentToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "student1@qveto.com", "password", "Student@123"), null).body()),
                    "token");
            String adminToken = JsonUtil.asString(JsonUtil.parseObject(
                    postJson(base + "/api/auth/login",
                            Map.of("email", "admin@qveto.com", "password", "Admin@123"), null).body()),
                    "token");

            // Student forbidden from Admin students roster
            HttpResponse<String> studentReq = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/admin/students"))
                            .header("X-Session-Token", studentToken)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(403, studentReq.statusCode(), "Student must receive 403 on GET /api/admin/students");

            // Admin retrieves roster with aggregated metrics & zero password hashes
            HttpResponse<String> adminReq = client.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/admin/students"))
                            .header("X-Session-Token", adminToken)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            Assert.assertEquals(200, adminReq.statusCode(), "Admin GET /api/admin/students should return 200 OK");
            Assert.assertFalse(adminReq.body().contains("passwordHash"), "Roster API must NEVER expose password hashes");

            List<Object> students = (List<Object>) JsonUtil.parseObject(adminReq.body()).get("students");
            Assert.assertTrue(students.size() >= 2, "Roster should include seeded student accounts");

            Map<String, Object> aarav = null;
            for (Object obj : students) {
                Map<String, Object> item = (Map<String, Object>) obj;
                Assert.assertEquals("STUDENT", JsonUtil.asString(item, "role"));
                if ("student1@qveto.com".equals(JsonUtil.asString(item, "email"))) {
                    aarav = item;
                }
            }
            Assert.assertNotNull(aarav, "Seeded student1@qveto.com must appear in roster");
            Assert.assertTrue(JsonUtil.asInt(aarav, "attemptsCount", 0) >= 1,
                    "Candidate roster entry should aggregate completed attempt count");
        } finally {
            server.stop();
        }
    }

    private HttpResponse<String> postJson(String url, Map<String, Object> body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JsonUtil.stringify(body)));
        if (token != null) {
            builder.header("X-Session-Token", token);
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
