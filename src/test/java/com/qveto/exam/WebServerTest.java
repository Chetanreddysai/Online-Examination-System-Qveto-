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
