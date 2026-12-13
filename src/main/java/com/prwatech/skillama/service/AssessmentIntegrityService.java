package com.prwatech.skillama.service;

import com.prwatech.skillama.model.ExamAttempt;
import com.prwatech.skillama.repository.ExamAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Soft integrity signals for admin review (never auto-fail the learner).
 * Covers timing anomalies and cross-attempt answer-similarity heuristics.
 */
@Service
@RequiredArgsConstructor
public class AssessmentIntegrityService {

    /** Seconds-per-question below this ⇒ soft TIMING_ANOMALY. */
    public static final double MIN_SECONDS_PER_QUESTION = 3.0;
    /** Jaccard overlap of selected-key fingerprints above this ⇒ soft ANSWER_SIMILARITY. */
    public static final double SIMILARITY_THRESHOLD = 0.85;
    private static final int SIMILARITY_COHORT_LIMIT = 40;

    private final ExamAttemptRepository examAttemptRepository;

    public IntegritySignals evaluateExam(
            String userId,
            String courseId,
            int questionCount,
            Integer timeSpentSeconds,
            Map<String, List<String>> selectedKeysByQuestion,
            int violationCount) {

        List<String> flags = new ArrayList<>();
        double risk = 0.0;

        if (questionCount > 0
                && timeSpentSeconds != null
                && timeSpentSeconds >= 0
                && timeSpentSeconds < questionCount * MIN_SECONDS_PER_QUESTION) {
            flags.add("TIMING_ANOMALY");
            risk += 0.35;
        }

        if (violationCount >= 3) {
            flags.add("FOCUS_VIOLATIONS");
            risk += Math.min(0.3, violationCount * 0.08);
        }

        String fingerprint = fingerprintAnswers(selectedKeysByQuestion);
        if (StringUtils.hasText(courseId) && StringUtils.hasText(fingerprint)) {
            List<ExamAttempt> peers = examAttemptRepository
                    .findByCourseIdOrderBySubmittedAtDesc(courseId, PageRequest.of(0, SIMILARITY_COHORT_LIMIT));
            for (ExamAttempt peer : peers) {
                if (peer == null || Objects.equals(peer.getUserId(), userId)) {
                    continue;
                }
                String peerFp = fingerprintFromAttempt(peer);
                if (!StringUtils.hasText(peerFp)) {
                    continue;
                }
                double overlap = jaccard(fingerprint, peerFp);
                if (overlap >= SIMILARITY_THRESHOLD) {
                    flags.add("ANSWER_SIMILARITY");
                    risk += 0.4;
                    break;
                }
            }
        }

        risk = Math.min(1.0, risk);
        return new IntegritySignals(flags, risk, fingerprint);
    }

    public IntegritySignals evaluateModuleQuiz(
            int questionCount, Integer timeSpentSeconds, int violationCount) {
        List<String> flags = new ArrayList<>();
        double risk = 0.0;
        if (questionCount > 0
                && timeSpentSeconds != null
                && timeSpentSeconds >= 0
                && timeSpentSeconds < questionCount * MIN_SECONDS_PER_QUESTION) {
            flags.add("TIMING_ANOMALY");
            risk += 0.35;
        }
        if (violationCount >= 3) {
            flags.add("FOCUS_VIOLATIONS");
            risk += Math.min(0.3, violationCount * 0.08);
        }
        return new IntegritySignals(flags, Math.min(1.0, risk), null);
    }

    /** Shuffle a mutable options list in place (correctKey stays on option.key). */
    public static <T> void shuffleInPlace(List<T> options) {
        if (options == null || options.size() < 2) {
            return;
        }
        Collections.shuffle(options);
    }

    public static String fingerprintAnswers(Map<String, List<String>> selectedKeysByQuestion) {
        if (selectedKeysByQuestion == null || selectedKeysByQuestion.isEmpty()) {
            return "";
        }
        return selectedKeysByQuestion.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> e.getKey() + "=" + normalizeKeys(e.getValue()))
                .collect(Collectors.joining("|"));
    }

    private static String fingerprintFromAttempt(ExamAttempt attempt) {
        if (attempt.getAnswers() == null || attempt.getAnswers().isEmpty()) {
            return "";
        }
        return attempt.getAnswers().stream()
                .filter(a -> a.getQuestionId() != null)
                .sorted((a, b) -> Integer.compare(a.getQuestionId(), b.getQuestionId()))
                .map(a -> {
                    List<String> keys = a.getSelectedKeys() != null && !a.getSelectedKeys().isEmpty()
                            ? a.getSelectedKeys()
                            : (StringUtils.hasText(a.getSelectedKey())
                                    ? List.of(a.getSelectedKey().split(","))
                                    : List.of());
                    return a.getQuestionId() + "=" + normalizeKeys(keys);
                })
                .collect(Collectors.joining("|"));
    }

    private static String normalizeKeys(List<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return "";
        }
        return keys.stream()
                .filter(StringUtils::hasText)
                .map(k -> k.trim().toUpperCase(Locale.ROOT))
                .sorted()
                .collect(Collectors.joining(","));
    }

    private static double jaccard(String a, String b) {
        Set<String> sa = Set.of(a.split("\\|"));
        Set<String> sb = Set.of(b.split("\\|"));
        if (sa.isEmpty() && sb.isEmpty()) {
            return 1.0;
        }
        Set<String> inter = new LinkedHashSet<>(sa);
        inter.retainAll(sb);
        Set<String> union = new LinkedHashSet<>(sa);
        union.addAll(sb);
        return union.isEmpty() ? 0.0 : ((double) inter.size()) / union.size();
    }

    public record IntegritySignals(List<String> flags, double riskScore, String answerFingerprint) {
        public IntegritySignals {
            flags = flags == null ? List.of() : List.copyOf(flags);
        }
    }
}
