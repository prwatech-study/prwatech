package com.prwatech.skillama.controller;

import com.prwatech.skillama.dto.AppendExamViolationRequestDTO;
import com.prwatech.skillama.dto.GlobalAiExamCourseRequestDTO;
import com.prwatech.skillama.dto.GlobalCertificationExamRequestDTO;
import com.prwatech.skillama.dto.StartCertificationExamRequestDTO;
import com.prwatech.skillama.dto.StartExamRequestDTO;
import com.prwatech.skillama.dto.SubmitExamAttemptRequestDTO;
import com.prwatech.skillama.exception.AiBudgetLimitException;
import com.prwatech.skillama.exception.FeatureNotLiveException;
import com.prwatech.skillama.exception.ResourceNotFoundException;
import com.prwatech.skillama.service.AdminPermissionService;
import com.prwatech.skillama.service.ExamService;
import com.prwatech.skillama.service.GlobalAiExamCourseService;
import com.prwatech.skillama.service.CertificationQuestionBankService;
import com.prwatech.skillama.service.GlobalCertificationExamService;
import com.prwatech.skillama.service.PlatformFeatureRolloutService;
import com.prwatech.skillama.service.ProctoringMediaService;
import com.prwatech.skillama.service.SkillamaAuthSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;

/** AI Exam endpoints — logged-in learners only, same auth pattern as AI Mentor. */
@RestController
@RequestMapping("/skillama/ai-exam")
@RequiredArgsConstructor
public class ExamController {

    private final ExamService examService;
    private final SkillamaAuthSupport skillamaAuthSupport;
    private final GlobalAiExamCourseService globalAiExamCourseService;
    private final GlobalCertificationExamService globalCertificationExamService;
    private final CertificationQuestionBankService certificationQuestionBankService;
    private final AdminPermissionService adminPermissionService;
    private final PlatformFeatureRolloutService platformFeatureRolloutService;
    private final ProctoringMediaService proctoringMediaService;

    @GetMapping("/certifications")
    public ResponseEntity<?> listCertifications(
            @RequestParam(required = false, defaultValue = "true") boolean activeOnly,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        requireGlobalCertification(userId);
        boolean admin = false;
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            admin = true;
        } catch (RuntimeException ignored) {
            // learners only see active certifications
        }
        return ResponseEntity.ok(globalCertificationExamService.listAll(admin ? activeOnly : true));
    }

    @GetMapping("/certifications/{id}")
    public ResponseEntity<?> getCertification(@PathVariable String id, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        requireGlobalCertification(userId);
        try {
            return ResponseEntity.ok(globalCertificationExamService.getById(id));
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @PostMapping("/certifications")
    public ResponseEntity<?> createCertification(
            @RequestBody GlobalCertificationExamRequestDTO request, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            return ResponseEntity.ok(globalCertificationExamService.create(request, userId));
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @PutMapping("/certifications/{id}")
    public ResponseEntity<?> updateCertification(
            @PathVariable String id,
            @RequestBody GlobalCertificationExamRequestDTO request,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            return ResponseEntity.ok(globalCertificationExamService.update(id, request, userId));
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @DeleteMapping("/certifications/{id}")
    public ResponseEntity<?> deleteCertification(
            @PathVariable String id, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            globalCertificationExamService.delete(id);
            return ResponseEntity.noContent().build();
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @PostMapping("/certifications/{id}/refresh-guidelines")
    public ResponseEntity<?> refreshCertificationGuidelines(
            @PathVariable String id, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            return ResponseEntity.ok(globalCertificationExamService.refreshGuidelines(id, userId));
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @GetMapping("/certifications/{id}/bank")
    public ResponseEntity<?> getCertificationBankStatus(
            @PathVariable String id, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            return ResponseEntity.ok(certificationQuestionBankService.getBankStatus(id));
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @GetMapping("/certifications/{id}/bank/questions")
    public ResponseEntity<?> listCertificationBankQuestions(
            @PathVariable String id, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            return ResponseEntity.ok(certificationQuestionBankService.listBankQuestions(id));
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @PostMapping("/certifications/{id}/bank/rebuild")
    public ResponseEntity<?> rebuildCertificationBank(
            @PathVariable String id, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            return ResponseEntity.ok(certificationQuestionBankService.requestRebuild(id, userId));
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @PostMapping("/certifications/start")
    public ResponseEntity<?> startCertificationExam(
            @RequestBody StartCertificationExamRequestDTO request, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        requireGlobalCertification(userId);
        try {
            return ResponseEntity.ok(examService.startCertificationExam(userId, request));
        } catch (AiBudgetLimitException e) {
            return ResponseEntity.status(429).body(e.toResponseBody());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(502).body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @GetMapping("/global-courses")
    public ResponseEntity<?> listGlobalCourses(HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        return ResponseEntity.ok(globalAiExamCourseService.listAll());
    }

    @PostMapping("/global-courses")
    public ResponseEntity<?> addGlobalCourse(
            @RequestBody GlobalAiExamCourseRequestDTO request, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            return ResponseEntity.ok(globalAiExamCourseService.create(request, userId));
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @PutMapping("/global-courses/{id}")
    public ResponseEntity<?> updateGlobalCourse(
            @PathVariable String id,
            @RequestBody GlobalAiExamCourseRequestDTO request,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            return ResponseEntity.ok(globalAiExamCourseService.update(id, request, userId));
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @DeleteMapping("/global-courses/{id}")
    public ResponseEntity<?> deleteGlobalCourse(
            @PathVariable String id, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            adminPermissionService.requireAdminOrOwner(userId);
            globalAiExamCourseService.delete(id);
            return ResponseEntity.noContent().build();
        } catch (RuntimeException e) {
            return mapGlobalCourseWriteError(e);
        }
    }

    @PostMapping("/start")
    public ResponseEntity<?> startExam(
            @RequestBody StartExamRequestDTO request, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(examService.startExam(userId, request));
        } catch (AiBudgetLimitException e) {
            return ResponseEntity.status(429).body(e.toResponseBody());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(502).body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /** Starts the exam clock and returns the questions — see ExamService.beginAttempt. */
    @PostMapping("/sessions/{examSessionId}/begin")
    public ResponseEntity<?> beginAttempt(
            @PathVariable String examSessionId,
            @RequestBody(required = false) Map<String, String> body,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            String clientInstanceId = body != null ? body.get("clientInstanceId") : null;
            return ResponseEntity.ok(examService.beginAttempt(userId, examSessionId, clientInstanceId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("status", "error", "message", e.getMessage(), "code", "SESSION_LOCKED"));
        }
    }

    @PostMapping("/attempts")
    public ResponseEntity<?> submitAttempt(
            @RequestBody SubmitExamAttemptRequestDTO request, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(examService.submitAttempt(userId, request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /** Incremental proctoring violation during a live exam session. */
    @PostMapping("/sessions/{examSessionId}/violations")
    public ResponseEntity<?> appendViolation(
            @PathVariable String examSessionId,
            @RequestBody AppendExamViolationRequestDTO body,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            if (body == null) {
                body = new AppendExamViolationRequestDTO();
            }
            body.setExamSessionId(examSessionId);
            int count = examService.appendViolation(userId, body);
            return ResponseEntity.ok(Map.of("status", "ok", "violationCount", count));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @PostMapping("/sessions/{examSessionId}/consent")
    public ResponseEntity<?> recordConsent(
            @PathVariable String examSessionId, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            examService.recordConsent(userId, examSessionId);
            return ResponseEntity.ok(Map.of("status", "ok"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /** Silent webcam still during a live exam (org webcam policy). */
    @PostMapping("/sessions/{examSessionId}/snapshots")
    public ResponseEntity<?> uploadSnapshot(
            @PathVariable String examSessionId,
            @RequestBody Map<String, String> body,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            examService.assertSessionOwnedBy(userId, examSessionId);
            var snap = proctoringMediaService.storeSnapshotBase64(
                    "exam", examSessionId, userId, body != null ? body.get("image") : null);
            return ResponseEntity.ok(Map.of("status", "ok", "snapshotId", snap.getId()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("status", "error", "message", "Snapshot upload failed"));
        }
    }

    /** Short video segment during a live exam (org videoCapture). Body: base64 webm. */
    @PostMapping("/sessions/{examSessionId}/video")
    public ResponseEntity<?> uploadVideoChunk(
            @PathVariable String examSessionId,
            @RequestBody Map<String, String> body,
            HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            String b64 = body != null ? body.get("chunk") : null;
            if (b64 == null || b64.isBlank()) {
                return ResponseEntity.badRequest().body(Map.of("status", "error", "message", "chunk is required"));
            }
            String raw = b64.contains(",") ? b64.substring(b64.indexOf(',') + 1) : b64;
            byte[] bytes = java.util.Base64.getDecoder().decode(raw);
            if (bytes.length > 2_500_000) {
                return ResponseEntity.badRequest().body(Map.of("status", "error", "message", "chunk too large"));
            }
            String contentType = body.getOrDefault("contentType", "video/webm");
            String key = examService.appendVideoChunk(userId, examSessionId, bytes, contentType);
            return ResponseEntity.ok(Map.of("status", "ok", "objectKey", key));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("status", "error", "message", "Video upload failed"));
        }
    }

    @GetMapping("/attempts")
    public ResponseEntity<?> listMyAttempts(
            @RequestParam(required = false) String courseId, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        List<?> attempts = examService.listMyAttempts(userId, courseId);
        return ResponseEntity.ok(attempts);
    }

    @GetMapping("/progress")
    public ResponseEntity<?> getProgressOverview(
            @RequestParam String courseId, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(examService.getProgressOverview(userId, courseId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @GetMapping("/attempts/{attemptId}/dashboard")
    public ResponseEntity<?> getResultDashboard(
            @PathVariable String attemptId, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(examService.getResultDashboard(userId, attemptId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @GetMapping("/recommendation")
    public ResponseEntity<?> getRecommendation(
            @RequestParam String courseId, HttpServletRequest httpRequest) {
        String userId = resolveUserId(httpRequest);
        if (userId == null) {
            return unauthorized();
        }
        try {
            return ResponseEntity.ok(examService.getRecommendation(userId, courseId));
        } catch (AiBudgetLimitException e) {
            return ResponseEntity.status(429).body(e.toResponseBody());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    private String resolveUserId(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        try {
            String userId = skillamaAuthSupport.resolveUserIdFromRequest(request);
            platformFeatureRolloutService.assertAccessible(PlatformFeatureRolloutService.AI_EXAM, userId);
            return userId;
        } catch (FeatureNotLiveException e) {
            throw e;
        } catch (Exception e) {
            return null;
        }
    }

    /** Global certifications mode — HIDDEN until Owner sets LIVE; staff (ADMIN/OWNER/TESTER) may test. */
    private void requireGlobalCertification(String userId) {
        platformFeatureRolloutService.assertAccessible(
                PlatformFeatureRolloutService.GLOBAL_CERTIFICATION, userId);
    }

    private ResponseEntity<Map<String, Object>> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("status", "error", "message", "Unauthorized"));
    }

    private ResponseEntity<Map<String, Object>> mapGlobalCourseWriteError(RuntimeException e) {
        String message = e.getMessage() != null ? e.getMessage() : "Request failed";
        if (e instanceof ResourceNotFoundException || message.toLowerCase().contains("not found")) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("status", "error", "message", message));
        }
        if (e instanceof IllegalStateException
                || message.contains("already enabled")
                || message.contains("already configured")
                || message.contains("already running")
                || message.contains("one certification bank rebuild")) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("status", "error", "message", message));
        }
        if (message.contains("Admin access") || message.contains("Forbidden") || message.contains("Access denied")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("status", "error", "message", "Admin or Owner access required"));
        }
        if (e instanceof IllegalArgumentException) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", message));
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("status", "error", "message", message));
    }
}
