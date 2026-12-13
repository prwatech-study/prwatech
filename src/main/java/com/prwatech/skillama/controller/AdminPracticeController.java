package com.prwatech.skillama.controller;

import com.prwatech.skillama.model.PracticeProblem;
import com.prwatech.skillama.model.PracticeUserProgress;
import com.prwatech.skillama.model.User;
import com.prwatech.skillama.repository.PracticeProblemRepository;
import com.prwatech.skillama.repository.PracticeUserProgressRepository;
import com.prwatech.skillama.repository.SkillamaUserRepository;
import com.prwatech.skillama.service.AdminPermissionService;
import com.prwatech.skillama.service.PracticeBankService;
import com.prwatech.skillama.service.SkillamaAuthSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Admin practice progress + CSV export (solved vs solutionViewed dual columns). */
@RestController
@RequestMapping("/skillama/admin/practice")
@RequiredArgsConstructor
public class AdminPracticeController {

    private final PracticeUserProgressRepository progressRepository;
    private final PracticeProblemRepository problemRepository;
    private final SkillamaUserRepository userRepository;
    private final SkillamaAuthSupport authSupport;
    private final AdminPermissionService adminPermissionService;
    private final PracticeBankService practiceBankService;

    @GetMapping("/progress")
    public ResponseEntity<?> progress(
            @RequestParam(required = false) String courseId, HttpServletRequest request) {
        String userId = authSupport.resolveUserIdFromRequest(request);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        adminPermissionService.requireAdminOrOwner(userId);
        return ResponseEntity.ok(buildRows(courseId));
    }

    /**
     * Poll while OWNER regenerate runs in the background.
     * Existing: POST /skillama/practice/courses/{courseId}/bank/regenerate
     * Omit {@code courseId} to list in-flight + recent jobs (for return-to-page UX).
     */
    @GetMapping("/bank/status")
    public ResponseEntity<?> bankStatus(
            @RequestParam(required = false) String courseId, HttpServletRequest request) {
        String userId = authSupport.resolveUserIdFromRequest(request);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        adminPermissionService.requireAdminOrOwner(userId);
        try {
            if (courseId == null || courseId.isBlank()) {
                return ResponseEntity.ok(practiceBankService.listStatuses());
            }
            return ResponseEntity.ok(practiceBankService.getStatus(courseId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @GetMapping(value = "/progress.csv", produces = "text/csv")
    public ResponseEntity<byte[]> progressCsv(
            @RequestParam(required = false) String courseId, HttpServletRequest request) {
        String userId = authSupport.resolveUserIdFromRequest(request);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        adminPermissionService.requireAdminOrOwner(userId);
        List<Map<String, Object>> rows = buildRows(courseId);
        StringBuilder sb = new StringBuilder();
        sb.append("userId,email,name,problemId,problemTitle,status,solutionViewed,failedSubmitCount,bestPassed,lastAttemptAt\n");
        for (Map<String, Object> r : rows) {
            sb.append(csv(r.get("userId"))).append(',')
                    .append(csv(r.get("email"))).append(',')
                    .append(csv(r.get("name"))).append(',')
                    .append(csv(r.get("problemId"))).append(',')
                    .append(csv(r.get("problemTitle"))).append(',')
                    .append(csv(r.get("status"))).append(',')
                    .append(csv(r.get("solutionViewed"))).append(',')
                    .append(csv(r.get("failedSubmitCount"))).append(',')
                    .append(csv(r.get("bestPassed"))).append(',')
                    .append(csv(r.get("lastAttemptAt"))).append('\n');
        }
        byte[] body = sb.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"practice-progress.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(body);
    }

    private List<Map<String, Object>> buildRows(String courseId) {
        Map<String, PracticeProblem> problems = problemRepository.findAll().stream()
                .filter(p -> courseId == null || courseId.isBlank() || courseId.equals(p.getCourseId()))
                .collect(Collectors.toMap(PracticeProblem::getId, p -> p, (a, b) -> a));
        List<Map<String, Object>> out = new ArrayList<>();
        for (PracticeUserProgress prog : progressRepository.findAll()) {
            PracticeProblem problem = problems.get(prog.getProblemId());
            if (problem == null) continue;
            User user = prog.getUserId() != null
                    ? userRepository.findById(prog.getUserId()).orElse(null) : null;
            Map<String, Object> row = new HashMap<>();
            row.put("userId", prog.getUserId());
            row.put("email", user != null ? user.getEmail() : null);
            row.put("name", user != null ? user.getName() : null);
            row.put("problemId", prog.getProblemId());
            row.put("problemTitle", problem.getTitle());
            row.put("courseId", problem.getCourseId());
            row.put("status", prog.getStatus());
            row.put("solutionViewed", Boolean.TRUE.equals(prog.getSolutionViewed()));
            row.put("failedSubmitCount", prog.getFailedSubmitCount());
            row.put("bestPassed", prog.getBestPassed());
            row.put("lastAttemptAt", prog.getLastAttemptAt());
            out.add(row);
        }
        return out;
    }

    private static String csv(Object v) {
        if (v == null) return "";
        String s = String.valueOf(v);
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
