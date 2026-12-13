package com.prwatech.skillama.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** A graded AI Exam submission. Pure self-assessment — no progression side effects. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "exam_attempts")
public class ExamAttempt {

    @Id
    private String id;

    @Indexed
    private String userId;

    @Indexed
    private String courseId;

    @Indexed
    private String certificationExamId;

    private String provider;
    private CertificationTier certificationTier;

    private String moduleId;
    private String topic;
    /** Real FK to CourseCurriculum, set only when the picker resolved a real module. */
    private String curriculumModuleId;
    /** Real FK to CourseCurriculum.Submodule, set only when the picker resolved a real submodule. */
    private String submoduleId;
    private ExamDifficulty difficulty;
    private ExamType examType;

    @Indexed
    private String examSessionId;

    private Integer score;
    private Integer maxScore;
    private Double percentage;

    @Builder.Default
    private List<AnswerRecord> answers = new ArrayList<>();

    /** Server-computed (session.startedAt -> now at submission) — never trusted from the client. */
    private Integer timeSpentSeconds;
    private Boolean overTimeLimit;
    private LocalDateTime submittedAt;

    /** AI-generated once at submission and stored — never regenerated on later views. */
    private String overallFeedback;
    private String recommendationText;

    /** Client-reported focus violations (tab switches / fullscreen exits) — informational only. */
    private Integer violationCount;

    /** Incremental violation event stream (server-appended during attempt). */
    @Builder.Default
    private List<ViolationEvent> violations = new ArrayList<>();

    private Double riskScore;

    @Builder.Default
    private List<String> riskFlags = new ArrayList<>();

    private String clientInstanceId;
    private LocalDateTime consentAt;
    private String accommodationProfileId;
    private String deviceFingerprint;
    private String clientIp;
    private LocalDateTime endsAt;

    @Builder.Default
    private List<String> snapshotIds = new ArrayList<>();

    @Builder.Default
    private List<String> videoObjectKeys = new ArrayList<>();

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ViolationEvent {
        private String type;
        private LocalDateTime at;
        private String meta;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnswerRecord {
        private Integer questionId;
        private String questionText;
        private ExamQuestionType questionType;
        private String selectedKey;
        private List<String> selectedKeys;
        private String correctKey;
        private List<String> correctKeys;
        private Boolean isCorrect;
        private String explanation;
        private String domain;
        private List<ExamSession.ExamOption> options;
    }
}
