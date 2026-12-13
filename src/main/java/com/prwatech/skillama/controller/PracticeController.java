package com.prwatech.skillama.controller;

import com.prwatech.skillama.service.AdminPermissionService;
import com.prwatech.skillama.service.PracticeBankService;
import com.prwatech.skillama.service.PracticeService;
import com.prwatech.skillama.service.SkillamaAuthSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping("/skillama/practice")
@RequiredArgsConstructor
public class PracticeController {

    private final PracticeService practiceService;
    private final PracticeBankService practiceBankService;
    private final SkillamaAuthSupport authSupport;
    private final AdminPermissionService adminPermissionService;

    private String resolveUserId(HttpServletRequest request) {
        return authSupport.resolveUserIdFromRequest(request);
    }

    private ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("status", "error", "message", "Unauthorized"));
    }

    @GetMapping("/topics")
    public ResponseEntity<?> topics(@RequestParam String courseId, HttpServletRequest request) {
        if (resolveUserId(request) == null) return unauthorized();
        return ResponseEntity.ok(practiceService.listTopics(courseId));
    }

    @GetMapping("/problems")
    public ResponseEntity<?> problems(
            @RequestParam String courseId,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String q,
            HttpServletRequest request) {
        String userId = resolveUserId(request);
        if (userId == null) return unauthorized();
        return ResponseEntity.ok(practiceService.listProblems(userId, courseId, tag, difficulty, q));
    }

    @GetMapping("/problems/{id}")
    public ResponseEntity<?> problem(@PathVariable String id, HttpServletRequest request) {
        String userId = resolveUserId(request);
        if (userId == null) return unauthorized();
        try {
            return ResponseEntity.ok(practiceService.getProblem(userId, id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @PutMapping("/problems/{id}/draft")
    public ResponseEntity<?> draft(
            @PathVariable String id, @RequestBody Map<String, String> body, HttpServletRequest request) {
        String userId = resolveUserId(request);
        if (userId == null) return unauthorized();
        try {
            practiceService.saveDraft(userId, id, body.get("code"), body.get("language"));
            return ResponseEntity.ok(Map.of("status", "ok"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @PostMapping("/problems/{id}/run")
    public ResponseEntity<?> run(
            @PathVariable String id, @RequestBody Map<String, String> body, HttpServletRequest request) {
        return judge(id, body, false, request);
    }

    @PostMapping("/problems/{id}/submit")
    public ResponseEntity<?> submit(
            @PathVariable String id, @RequestBody Map<String, String> body, HttpServletRequest request) {
        return judge(id, body, true, request);
    }

    private ResponseEntity<?> judge(
            String id, Map<String, String> body, boolean submit, HttpServletRequest request) {
        String userId = resolveUserId(request);
        if (userId == null) return unauthorized();
        try {
            return ResponseEntity.ok(practiceService.runOrSubmit(
                    userId,
                    id,
                    body != null ? body.get("code") : null,
                    body != null ? body.get("language") : null,
                    submit,
                    body != null ? body.get("idempotencyKey") : null));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(502).body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @PostMapping("/problems/{id}/hint")
    public ResponseEntity<?> hint(
            @PathVariable String id, @RequestBody(required = false) Map<String, String> body, HttpServletRequest request) {
        String userId = resolveUserId(request);
        if (userId == null) return unauthorized();
        try {
            return ResponseEntity.ok(practiceService.requestHint(
                    userId, id, body != null ? body.get("failingVisible") : null));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(502).body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @PostMapping("/problems/{id}/solution")
    public ResponseEntity<?> solution(@PathVariable String id, HttpServletRequest request) {
        String userId = resolveUserId(request);
        if (userId == null) return unauthorized();
        try {
            return ResponseEntity.ok(practiceService.unlockSolution(userId, id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @GetMapping("/progress")
    public ResponseEntity<?> progress(HttpServletRequest request) {
        String userId = resolveUserId(request);
        if (userId == null) return unauthorized();
        return ResponseEntity.ok(practiceService.listProgress(userId));
    }

    @PostMapping("/courses/{courseId}/bank/regenerate")
    public ResponseEntity<?> regenerateBank(@PathVariable String courseId, HttpServletRequest request) {
        String userId = resolveUserId(request);
        if (userId == null) return unauthorized();
        try {
            adminPermissionService.requireOwner(userId);
            return ResponseEntity.accepted().body(practiceBankService.startRegenerate(courseId, userId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("status", "error", "message", e.getMessage()));
        } catch (Exception e) {
            if (e.getMessage() != null && e.getMessage().toLowerCase().contains("owner")) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("status", "error", "message", e.getMessage()));
            }
            throw e;
        }
    }
}
