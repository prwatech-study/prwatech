package com.prwatech.skillama.controller;

import com.prwatech.authentication.security.JwtUtils;
import com.prwatech.skillama.dto.*;
import com.prwatech.skillama.model.User;
import com.prwatech.skillama.service.CourseShareService;
import com.prwatech.skillama.service.FreemiumService;
import com.prwatech.skillama.service.ReferralShareService;
import com.prwatech.skillama.service.LmsThemeService;
import com.prwatech.skillama.service.ModuleQuizService;
import com.prwatech.skillama.service.ProctoringPolicyService;
import com.prwatech.skillama.service.UpgradeRequestService;
import com.prwatech.skillama.service.PlatformFeatureRolloutService;
import com.prwatech.skillama.service.ProgressReconciliationService;
import com.prwatech.skillama.service.UserProfileService;
import com.prwatech.skillama.service.UserService;
import com.prwatech.skillama.service.SkillamaAuthSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/skillama/user-profile")
@RequiredArgsConstructor
public class UserProfileController {
    
    private final UserProfileService userProfileService;
    private final UserService userService;
    private final FreemiumService freemiumService;
    private final ReferralShareService referralShareService;
    private final CourseShareService courseShareService;
    private final UpgradeRequestService upgradeRequestService;
    private final LmsThemeService lmsThemeService;
    private final ProgressReconciliationService progressReconciliationService;
    private final ModuleQuizService moduleQuizService;
    private final ProctoringPolicyService proctoringPolicyService;
    private final JwtUtils jwtUtils;
    private final SkillamaAuthSupport skillamaAuthSupport;
    private final com.prwatech.skillama.service.AiUsageService aiUsageService;
    private final com.prwatech.skillama.service.SkillamaCertificateService skillamaCertificateService;
    private final com.prwatech.skillama.service.LearnerEngagementService learnerEngagementService;

    @Autowired(required = false)
    private PlatformFeatureRolloutService platformFeatureRolloutService;
    
    private static final String SESSION_COOKIE_NAME = "skillama_session_id";
    
    // ========== Session Management ==========
    
    /**
     * Initialize guest session for non-logged-in users
     * Public endpoint - no authentication required
     */
    @PostMapping("/guest/init")
    public ResponseEntity<Map<String, Object>> initializeGuestSession(
            @RequestBody(required = false) InitGuestSessionRequestDTO request,
            HttpServletResponse response) {
        
        if (request == null) {
            request = InitGuestSessionRequestDTO.builder().build();
        }
        
        Map<String, Object> result = userProfileService.initializeGuestSession(request);
        String sessionId = (String) result.get("sessionId");
        
        // Set session cookie
        Cookie cookie = new Cookie(SESSION_COOKIE_NAME, sessionId);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(7 * 24 * 60 * 60); // 7 days
        response.addCookie(cookie);
        
        return ResponseEntity.ok(result);
    }
    
    /**
     * Migrate guest session to user account
     * Requires authentication
     */
    @PostMapping("/guest/migrate")
    public ResponseEntity<Map<String, Object>> migrateGuestSession(
            @RequestBody MigrateGuestSessionRequestDTO request,
            HttpServletRequest httpRequest) {
        
        String userId = extractUserIdFromRequest(httpRequest);
        Map<String, Object> result = userProfileService.migrateGuestSession(userId, request.getSessionId());
        return ResponseEntity.ok(result);
    }
    
    // ========== Access Control ==========
    
    /**
     * Get complete access control information
     * Works for both logged-in and guest users
     * Automatically creates guest session if neither sessionId nor userId is present
     */
    @GetMapping("/access-control")
    public ResponseEntity<AccessControlResponseDTO> getAccessControl(
        @RequestParam(required = false) String courseId,
        @RequestParam(defaultValue = "false") boolean reconcile,
        HttpServletRequest request,
            HttpServletResponse response) {
        
        String sessionId = getSessionIdFromRequest(request);
        String userId = getUserIdFromRequest(request);
        
        // Log for debugging
        org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger(UserProfileController.class);
        logger.debug("Access control request: userId={}, sessionId={}, courseId={}", userId, sessionId, courseId);
        
        // Auto guest session only when anonymous and no explicit course scope.
        // With courseId + Bearer token, learners must not hit guest-course bootstrap.
        if (sessionId == null && userId == null && !StringUtils.hasText(courseId)) {
            logger.debug("No session or user ID found, creating guest session");
            Map<String, Object> initResult = userProfileService.initializeGuestSession(
                    InitGuestSessionRequestDTO.builder().build());
            sessionId = (String) initResult.get("sessionId");
            
            // Set session cookie
            Cookie cookie = new Cookie(SESSION_COOKIE_NAME, sessionId);
            cookie.setHttpOnly(true);
            cookie.setPath("/");
            cookie.setMaxAge(7 * 24 * 60 * 60); // 7 days
            response.addCookie(cookie);
        }

        if (sessionId == null && userId == null) {
            return ResponseEntity.status(401).build();
        }

        // Optional: merge legacy progress (first LMS open only — not every course switch).
        if (reconcile && userId != null && StringUtils.hasText(courseId)) {
            try {
                progressReconciliationService.reconcileForUser(
                        userId,
                        ReconcileProgressRequestDTO.builder().courseId(courseId).build());
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger(UserProfileController.class)
                        .warn("Access-control reconcile skipped for user {} course {}: {}",
                                userId, courseId, e.getMessage());
            }
        }
        
        AccessControlResponseDTO accessControl = userProfileService.getAccessControl(
                profilingSessionId(sessionId, userId), userId, courseId);
        return ResponseEntity.ok(accessControl);
    }
    
    /**
     * Check if specific lecture is accessible
     */
    @GetMapping("/lectures/{lectureLabel}/access")
    public ResponseEntity<LectureAccessDTO> checkLectureAccess(
            @PathVariable String lectureLabel,
            @RequestParam String courseId,
            HttpServletRequest request) {
        
        String sessionId = getSessionIdFromRequest(request);
        String userId = getUserIdFromRequest(request);
        
        LectureAccessDTO access = userProfileService.checkLectureAccess(
                profilingSessionId(sessionId, userId), userId, lectureLabel, courseId);
        return ResponseEntity.ok(access);
    }
    
    // ========== Lecture Tracking ==========
    
    /**
     * Mark lecture as completed
     */
    @PostMapping("/lectures/complete")
    public ResponseEntity<Map<String, Object>> completeLecture(
            @RequestBody CompleteLectureRequestDTO request,
            HttpServletRequest httpRequest) {
        
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        
        Map<String, Object> result = userProfileService.completeLecture(
                profilingSessionId(sessionId, userId), userId, request);
        return ResponseEntity.ok(result);
    }
    
    /**
     * Update lecture progress (in-progress)
     */
    @PostMapping("/lectures/progress")
    public ResponseEntity<Map<String, Object>> updateLectureProgress(
            @RequestBody UpdateLectureProgressRequestDTO request,
            HttpServletRequest httpRequest) {
        
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        
        Map<String, Object> result = userProfileService.updateLectureProgress(
                profilingSessionId(sessionId, userId), userId, request);
        return ResponseEntity.ok(result);
    }

    /**
     * Merge dashboard/legacy completion data into profiling (UserProfile) for LMS locks.
     */
    @PostMapping("/progress/reconcile")
    public ResponseEntity<ReconcileProgressResultDTO> reconcileProgress(
            @RequestBody ReconcileProgressRequestDTO request,
            HttpServletRequest httpRequest) {
        String userId = extractUserIdFromRequest(httpRequest);
        return ResponseEntity.ok(progressReconciliationService.reconcileForUser(userId, request));
    }

    // ========== Module Quiz ==========

    @PostMapping("/module-quiz/sessions")
    public ResponseEntity<?> createModuleQuizSession(
            @RequestBody CreateModuleQuizSessionRequestDTO request,
            HttpServletRequest httpRequest) {
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        if (sessionId == null && userId == null) {
            return ResponseEntity.status(401).build();
        }
        try {
            if (platformFeatureRolloutService != null && userId != null) {
                platformFeatureRolloutService.assertAccessible("module_quiz", userId);
            }
            return ResponseEntity.ok(moduleQuizService.createSession(
                    profilingSessionId(sessionId, userId), userId, request));
        } catch (com.prwatech.skillama.exception.FeatureNotLiveException e) {
            return ResponseEntity.status(403).body(Map.of(
                    "status", "error",
                    "message", e.getMessage(),
                    "code", com.prwatech.skillama.exception.FeatureNotLiveException.CODE));
        } catch (com.prwatech.skillama.exception.AiBudgetLimitException e) {
            return ResponseEntity.status(429).body(e.toResponseBody());
        } catch (com.prwatech.skillama.exception.QuizGenerationFailedException e) {
            return ResponseEntity.status(502).body(Map.of(
                    "status", "error",
                    "message", e.getMessage(),
                    "skipEligible", e.isSkipEligible()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(502).body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @PostMapping("/module-quiz/attempts")
    public ResponseEntity<?> submitModuleQuizAttempt(
            @RequestBody SubmitModuleQuizAttemptRequestDTO request,
            HttpServletRequest httpRequest) {
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        if (sessionId == null && userId == null) {
            return ResponseEntity.status(401).build();
        }
        try {
            return ResponseEntity.ok(moduleQuizService.submitAttempt(
                    profilingSessionId(sessionId, userId), userId, request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409).body(Map.of(
                    "status", "error", "message", e.getMessage(), "code", "SESSION_LOCKED"));
        }
    }

    @GetMapping("/proctoring-policy")
    public ResponseEntity<?> proctoringPolicy(HttpServletRequest httpRequest) {
        String userId = getUserIdFromRequest(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok(proctoringPolicyService.learnerPolicy(userId));
    }

    @PostMapping("/module-quiz/sessions/{quizSessionId}/violations")
    public ResponseEntity<?> appendModuleQuizViolation(
            @PathVariable String quizSessionId,
            @RequestBody Map<String, String> body,
            HttpServletRequest httpRequest) {
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        if (sessionId == null && userId == null) {
            return ResponseEntity.status(401).build();
        }
        try {
            int count = moduleQuizService.appendViolation(
                    profilingSessionId(sessionId, userId),
                    userId,
                    quizSessionId,
                    body != null ? body.get("type") : null,
                    body != null ? body.get("meta") : null);
            return ResponseEntity.ok(Map.of("violationCount", count));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @PostMapping("/module-quiz/sessions/{quizSessionId}/consent")
    public ResponseEntity<?> recordModuleQuizConsent(
            @PathVariable String quizSessionId,
            HttpServletRequest httpRequest) {
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        if (sessionId == null && userId == null) {
            return ResponseEntity.status(401).build();
        }
        try {
            moduleQuizService.recordConsent(profilingSessionId(sessionId, userId), userId, quizSessionId);
            return ResponseEntity.ok(Map.of("status", "ok"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /**
     * After failing the module quiz at least twice, skip ahead to the next module.
     * The quiz stays pending until the learner eventually passes it.
     */
    @PostMapping("/module-quiz/skip")
    public ResponseEntity<?> skipModuleQuiz(
            @RequestBody SkipModuleQuizRequestDTO request,
            HttpServletRequest httpRequest) {
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        if (sessionId == null && userId == null) {
            return ResponseEntity.status(401).build();
        }
        try {
            return ResponseEntity.ok(moduleQuizService.skipModuleQuiz(
                    profilingSessionId(sessionId, userId),
                    userId,
                    request != null ? request.getCourseId() : null,
                    request != null ? request.getModuleName() : null));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /**
     * Learner's own module-quiz history with full answer detail (transparent review).
     * Optional courseId / moduleName filters. Requires Bearer token or guest session cookie.
     */
    @GetMapping("/module-quiz/attempts")
    public ResponseEntity<List<ModuleQuizAttemptDetailDTO>> getModuleQuizAttempts(
            @RequestParam(required = false) String courseId,
            @RequestParam(required = false) String moduleName,
            HttpServletRequest httpRequest) {
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        if (sessionId == null && userId == null) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok(moduleQuizService.getMyAttemptDetails(
                profilingSessionId(sessionId, userId), userId, courseId, moduleName));
    }
    
    // ========== Chat Tracking ==========

    /**
     * Paginated chat history (max 50 per page). Requires session cookie or Bearer token.
     */
    @GetMapping("/chat/history")
    public ResponseEntity<List<ChatHistoryItemDTO>> getChatHistory(
            @RequestParam(required = false) String courseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpServletRequest httpRequest) {
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        if (sessionId == null && userId == null) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok(
                userProfileService.getChatHistory(
                        profilingSessionId(sessionId, userId), userId, courseId, page, size));
    }

    /**
     * Proxies a chat interaction's spoken-answer audio bytes — the raw ai-tutor URL never
     * reaches the client, only the audio itself, after a session/user ownership check.
     */
    @GetMapping("/chat/history/{interactionId}/audio")
    public ResponseEntity<?> getChatInteractionAudio(
            @PathVariable String interactionId, HttpServletRequest httpRequest) {
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        if (sessionId == null && userId == null) {
            return ResponseEntity.status(401).build();
        }
        try {
            com.prwatech.skillama.dto.ProxiedAudioDTO audio = userProfileService.getChatInteractionAudio(
                    profilingSessionId(sessionId, userId), userId, interactionId);
            return ResponseEntity.ok()
                    .contentType(org.springframework.http.MediaType.parseMediaType(audio.getContentType()))
                    .body(audio.getData());
        } catch (com.prwatech.common.exception.NotFoundException e) {
            return ResponseEntity.notFound().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.status(502).body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /**
     * Answers + persists a chat question in one call (text mode only for now — voice
     * recording still uses the older {@link #trackChat} + browser-direct-to-ai-tutor path).
     */
    @PostMapping("/chat/ask")
    public ResponseEntity<?> askChat(
            @RequestBody ChatAskRequestDTO request,
            HttpServletRequest httpRequest) {
        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);
        try {
            return ResponseEntity.ok(userProfileService.askChat(
                    profilingSessionId(sessionId, userId), userId, request));
        } catch (com.prwatech.skillama.exception.AiBudgetLimitException e) {
            return ResponseEntity.status(429).body(e.toResponseBody());
        } catch (com.prwatech.skillama.exception.GuestChatLimitException e) {
            return ResponseEntity.status(429).body(Map.of(
                    "status", "error", "message", e.getMessage(), "guestChatLimitReached", true));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(502).body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /**
     * Track chat question/answer
     */
    @PostMapping("/chat/track")
    public ResponseEntity<Map<String, Object>> trackChat(
            @RequestBody TrackChatRequestDTO request,
            HttpServletRequest httpRequest) {

        String sessionId = getSessionIdFromRequest(httpRequest);
        String userId = getUserIdFromRequest(httpRequest);

        Map<String, Object> result = userProfileService.trackChat(
                profilingSessionId(sessionId, userId), userId, request);
        return ResponseEntity.ok(result);
    }
    
    // ========== Freemium ==========

    @GetMapping("/freemium")
    public ResponseEntity<FreemiumStatusDTO> getFreemiumStatus(HttpServletRequest request) {
        String userId = extractUserIdFromRequest(request);
        return ResponseEntity.ok(freemiumService.getStatus(userId));
    }

    @PostMapping("/freemium/consume-query")
    public ResponseEntity<?> consumeQuery(
            @RequestBody(required = false) ConsumeQueryRequestDTO body,
            HttpServletRequest request) {
        try {
            String userId = extractUserIdFromRequest(request);
            return ResponseEntity.ok(freemiumService.consumeQuery(userId, body));
        } catch (com.prwatech.skillama.exception.AiBudgetLimitException e) {
            return ResponseEntity.status(429).body(e.toResponseBody());
        } catch (IllegalStateException e) {
            return ResponseEntity.status(429).body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @GetMapping("/ai-usage/breakdown")
    public ResponseEntity<?> getAiUsageBreakdown(HttpServletRequest request) {
        String userId = extractUserIdFromRequest(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("status", "error", "message", "Unauthorized"));
        }
        return ResponseEntity.ok(aiUsageService.getUserModuleBreakdown(userId));
    }

    @PostMapping("/ai-usage/record")
    public ResponseEntity<Map<String, Object>> recordAiUsage(
            @RequestBody AiUsageRecordRequestDTO body,
            HttpServletRequest request) {
        try {
            String userId = extractUserIdFromRequest(request);
            if (body != null) {
                body.setUserId(userId);
            }
            return ResponseEntity.ok(Map.of(
                    "status", "ok",
                    "recorded", aiUsageService.recordUsage(body) != null));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("status", "error", "message", "Unauthorized"));
        }
    }

    @PostMapping("/upgrade-interest")
    public ResponseEntity<?> recordUpgradeInterest(
            @RequestBody UpgradeInterestRequestDTO body,
            HttpServletRequest request) {
        try {
            String userId = extractUserIdFromRequest(request);
            return ResponseEntity.ok(upgradeRequestService.recordInterest(userId, body));
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("status", "error", "message", "Unauthorized"));
        }
    }

    @PostMapping("/lms-theme")
    public ResponseEntity<?> recordLmsThemeSwitch(
            @RequestBody LmsThemeSwitchRequestDTO body,
            HttpServletRequest request) {
        try {
            String userId = extractUserIdFromRequest(request);
            lmsThemeService.recordThemeSwitch(userId, body);
            return ResponseEntity.ok(Map.of("status", "success"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("status", "error", "message", "Unauthorized"));
        }
    }

    @PostMapping("/referral/apply")
    public ResponseEntity<?> applyReferral(
            @RequestBody ReferralApplyRequestDTO body,
            HttpServletRequest request) {
        try {
            String userId = extractUserIdFromRequest(request);
            return ResponseEntity.ok(freemiumService.applyReferral(userId, body.getCode()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @GetMapping("/referral/code")
    public ResponseEntity<Map<String, String>> getReferralCode(HttpServletRequest request) {
        String userId = extractUserIdFromRequest(request);
        return ResponseEntity.ok(Map.of("code", freemiumService.getReferralCode(userId)));
    }

    /** Referral code, signup link, and formatted share message for WhatsApp / email / social. */
    @GetMapping("/referral/share")
    public ResponseEntity<Map<String, Object>> getReferralSharePayload(HttpServletRequest request) {
        String userId = extractUserIdFromRequest(request);
        return ResponseEntity.ok(referralShareService.getSharePayload(userId));
    }

    @PostMapping("/referral/share/track")
    public ResponseEntity<Map<String, String>> trackReferralShare(
            @RequestBody ReferralShareTrackRequestDTO body,
            HttpServletRequest request) {
        try {
            String userId = extractUserIdFromRequest(request);
            referralShareService.trackShare(userId, body.getChannel());
            return ResponseEntity.ok(Map.of("status", "success"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /** Records a course share on Instagram/LinkedIn and rewards credits the first time per (user, course, platform). */
    @PostMapping("/course/share/track")
    public ResponseEntity<Map<String, Object>> trackCourseShare(
            @RequestBody CourseShareTrackRequestDTO body,
            HttpServletRequest request) {
        try {
            String userId = extractUserIdFromRequest(request);
            int credits = courseShareService.trackShare(userId, body.getCourseId(), body.getPlatform());
            return ResponseEntity.ok(Map.of("status", "success", "credits", credits));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /** This user's course-share reward history (course, platform, credits, when) — for transparency. */
    @GetMapping("/course/share/history")
    public ResponseEntity<List<CourseShareHistoryItemDTO>> getCourseShareHistory(HttpServletRequest request) {
        String userId = extractUserIdFromRequest(request);
        return ResponseEntity.ok(courseShareService.getShareHistory(userId));
    }

    // ========== Learner engagement (memory / streak / locale) ==========

    @GetMapping("/engagement")
    public ResponseEntity<LearnerEngagementDTO> getEngagement(HttpServletRequest request) {
        String userId = extractUserIdFromRequest(request);
        return ResponseEntity.ok(learnerEngagementService.getEngagement(userId));
    }

    @PutMapping("/engagement")
    public ResponseEntity<?> updateEngagement(
            @RequestBody UpdateLearnerEngagementDTO body,
            HttpServletRequest request) {
        try {
            String userId = extractUserIdFromRequest(request);
            return ResponseEntity.ok(learnerEngagementService.updateEngagement(userId, body));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    @PostMapping("/engagement/activity")
    public ResponseEntity<?> recordLearningActivity(HttpServletRequest request) {
        try {
            String userId = extractUserIdFromRequest(request);
            return ResponseEntity.ok(learnerEngagementService.recordActivity(userId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    // ========== Certificates ==========

    /**
     * Certificate metadata for a completed Skillama course (JSON).
     */
    @GetMapping("/certificate")
    public ResponseEntity<com.prwatech.skillama.dto.SkillamaCertificateDetailsDTO> getCertificateDetails(
            @RequestParam String courseId,
            HttpServletRequest request) {
        String userId = extractUserIdFromRequest(request);
        return ResponseEntity.ok(skillamaCertificateService.getDetails(userId, courseId));
    }

    /**
     * Downloadable PDF certificate for a completed Skillama course.
     */
    @GetMapping("/certificate/pdf")
    public ResponseEntity<org.springframework.core.io.ByteArrayResource> downloadCertificatePdf(
            @RequestParam String courseId,
            HttpServletRequest request) throws java.io.IOException {
        String userId = extractUserIdFromRequest(request);
        java.io.ByteArrayInputStream pdfStream =
                skillamaCertificateService.generatePdf(userId, courseId);
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add("Content-Disposition", "inline; filename=skillama-certificate.pdf");
        return ResponseEntity.ok()
                .headers(headers)
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .body(new org.springframework.core.io.ByteArrayResource(
                        org.apache.commons.io.IOUtils.toByteArray(pdfStream)));
    }

    // ========== Helper Methods ==========
    
    private String getSessionIdFromRequest(HttpServletRequest request) {
        // Try to get from cookie first
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (SESSION_COOKIE_NAME.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        
        // Try to get from header
        String sessionHeader = request.getHeader("X-Session-Id");
        if (sessionHeader != null && !sessionHeader.isEmpty()) {
            return sessionHeader;
        }
        
        return null;
    }
    
    private String getUserIdFromRequest(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            try {
                return skillamaAuthSupport.resolveUserIdFromRequest(request);
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }
    
    private String extractUserIdFromRequest(HttpServletRequest request) {
        return skillamaAuthSupport.resolveUserIdFromRequest(request);
    }

    /** Logged-in learners must use their user profile, not an old guest session cookie. */
    private static String profilingSessionId(String sessionId, String userId) {
        return userId != null ? null : sessionId;
    }
}

