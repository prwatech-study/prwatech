package com.prwatech.skillama.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.services.lambda.LambdaClient;
import software.amazon.awssdk.services.lambda.model.InvokeRequest;
import software.amazon.awssdk.services.lambda.model.InvokeResponse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Invokes a skillama-compiler-* Lambda. The family (python, java, native, …) selects the
 * function. The runtime id inside the payload selects the version. Validation of which
 * runtime a course may use happens in {@link CompilerCatalog} before this is called.
 */
@Service
@RequiredArgsConstructor
public class CompilerSandboxService {

    private final LambdaClient lambdaClient;
    private final ObjectMapper objectMapper;

    @Value("${aws.lambda.compiler-function-prefix:skillama-compiler-}")
    private String functionPrefix;

    public PracticalSandboxService.SandboxResult execute(
            String lambdaFamily, String runtime, String code, String stdin, boolean preferPytest) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("runtime", runtime);
        payload.put("code", code);
        payload.put("runner", preferPytest ? "auto" : "script");
        if (stdin != null && !stdin.isBlank()) {
            // Scanner.nextLine(), input(), and cin see a line only after a newline.
            // The editor's input box is a single line, so it never includes one.
            if (!stdin.endsWith("\n")) {
                stdin = stdin + "\n";
            }
            payload.put("stdin", stdin);
        }

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to build compiler invoke payload", e);
        }

        InvokeResponse response;
        try {
            response = lambdaClient.invoke(InvokeRequest.builder()
                    .functionName(functionPrefix + lambdaFamily)
                    .payload(SdkBytes.fromUtf8String(payloadJson))
                    .build());
        } catch (Exception e) {
            throw new IllegalStateException("Compiler execution unavailable: " + e.getMessage(), e);
        }

        String responseBody = response.payload().asUtf8String();
        if (response.functionError() != null) {
            throw new IllegalStateException("Compiler execution failed: " + responseBody);
        }

        JsonNode json;
        try {
            json = objectMapper.readTree(responseBody);
        } catch (Exception e) {
            throw new IllegalStateException("Compiler returned an unreadable response: " + responseBody, e);
        }

        return PracticalSandboxService.SandboxResult.builder()
                .status(json.path("status").asText(null))
                .stdout(json.path("stdout").asText(null))
                .error(json.path("error").asText(null))
                .violations(List.of())
                .figures(List.of())
                .build();
    }

    /**
     * Batch judge: prefer one Lambda invoke with {@code mode=judge}.
     * If the deployed function ignores judge mode (legacy single-run shape), fall back to
     * sequential {@link #execute} + local stdout compare so Practice QA still works.
     */
    public JudgeResult judge(
            String lambdaFamily,
            String runtime,
            String code,
            boolean preferPytest,
            List<Map<String, Object>> cases) {
        List<Map<String, Object>> safeCases = cases != null ? cases : List.of();
        if (safeCases.isEmpty()) {
            return JudgeResult.builder()
                    .status("error")
                    .error("cases must be a non-empty list")
                    .passed(0)
                    .total(0)
                    .cases(List.of())
                    .build();
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("mode", "judge");
        payload.put("runtime", runtime);
        payload.put("code", code);
        payload.put("runner", preferPytest ? "auto" : "script");
        payload.put("cases", safeCases);

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to build judge invoke payload", e);
        }

        try {
            InvokeResponse response = lambdaClient.invoke(InvokeRequest.builder()
                    .functionName(functionPrefix + lambdaFamily)
                    .payload(SdkBytes.fromUtf8String(payloadJson))
                    .build());
            String responseBody = response.payload().asUtf8String();
            if (response.functionError() != null) {
                throw new IllegalStateException("Judge execution failed: " + responseBody);
            }
            JsonNode json = objectMapper.readTree(responseBody);
            if (isJudgeResponse(json)) {
                return parseJudgeResponse(json);
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            // Fall through to sequential execute — covers parse errors / legacy Lambdas.
        }

        return judgeViaSequentialExecute(lambdaFamily, runtime, code, preferPytest, safeCases);
    }

    /** True when Lambda returned the batch-judge contract (not a single run). */
    static boolean isJudgeResponse(JsonNode json) {
        if (json == null || json.isMissingNode() || json.isNull()) {
            return false;
        }
        if (json.has("passed") || json.has("total")) {
            return true;
        }
        JsonNode casesNode = json.get("cases");
        return casesNode != null && casesNode.isArray();
    }

    private static JudgeResult parseJudgeResponse(JsonNode json) {
        List<JudgeCaseResult> caseResults = new java.util.ArrayList<>();
        JsonNode casesNode = json.path("cases");
        if (casesNode.isArray()) {
            for (JsonNode c : casesNode) {
                caseResults.add(JudgeCaseResult.builder()
                        .name(c.path("name").asText(null))
                        .verdict(c.path("verdict").asText(null))
                        .actual(c.path("actual").asText(null))
                        .expected(c.path("expected").asText(null))
                        .error(c.path("error").asText(null))
                        .build());
            }
        }
        int total = json.path("total").asInt(caseResults.size());
        int passed = json.path("passed").asInt(0);
        return JudgeResult.builder()
                .status(json.path("status").asText(null))
                .error(json.path("error").asText(null))
                .passed(passed)
                .total(total)
                .cases(caseResults)
                .build();
    }

    private JudgeResult judgeViaSequentialExecute(
            String lambdaFamily,
            String runtime,
            String code,
            boolean preferPytest,
            List<Map<String, Object>> cases) {
        List<JudgeCaseResult> caseResults = new java.util.ArrayList<>();
        int passed = 0;
        for (int i = 0; i < cases.size(); i++) {
            Map<String, Object> c = cases.get(i);
            String name = c.get("name") != null ? String.valueOf(c.get("name")) : ("case_" + (i + 1));
            String input = c.get("input") != null ? String.valueOf(c.get("input")) : "";
            String expected = c.get("expected") != null ? String.valueOf(c.get("expected")) : "";
            try {
                PracticalSandboxService.SandboxResult run =
                        execute(lambdaFamily, runtime, code, input, preferPytest);
                String status = run.getStatus() != null ? run.getStatus() : "error";
                String actual = normalizeOutput(run.getStdout());
                String exp = normalizeOutput(expected);
                String verdict;
                String err = null;
                if (!"ok".equalsIgnoreCase(status)) {
                    String rawErr = run.getError() != null ? run.getError() : "";
                    String lower = rawErr.toLowerCase();
                    if (lower.contains("timeout") || lower.contains("timed out")) {
                        verdict = "TLE";
                    } else if (lower.contains("compil")) {
                        verdict = "CE";
                    } else {
                        verdict = "RE";
                    }
                    err = rawErr;
                } else if (actual.equals(exp)) {
                    verdict = "AC";
                    passed++;
                } else {
                    verdict = "WA";
                }
                caseResults.add(JudgeCaseResult.builder()
                        .name(name)
                        .verdict(verdict)
                        .actual(actual)
                        .expected(exp)
                        .error(err)
                        .build());
            } catch (Exception e) {
                caseResults.add(JudgeCaseResult.builder()
                        .name(name)
                        .verdict("RE")
                        .error(e.getMessage())
                        .build());
            }
        }
        return JudgeResult.builder()
                .status("ok")
                .passed(passed)
                .total(caseResults.size())
                .cases(caseResults)
                .build();
    }

    /** Match lambda/compiler/handler.py _normalize_output for WA/AC compare. */
    static String normalizeOutput(String text) {
        if (text == null) {
            return "";
        }
        String[] rawLines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        java.util.ArrayList<String> lines = new java.util.ArrayList<>();
        for (String line : rawLines) {
            lines.add(line.replaceAll("\\s+$", ""));
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
        }
        return String.join("\n", lines);
    }

    @lombok.Builder
    @lombok.Getter
    public static class JudgeResult {
        private String status;
        private String error;
        private int passed;
        private int total;
        private List<JudgeCaseResult> cases;
    }

    @lombok.Builder
    @lombok.Getter
    public static class JudgeCaseResult {
        private String name;
        private String verdict;
        private String actual;
        private String expected;
        private String error;
    }
}
