package com.prwatech.skillama.service;

import com.prwatech.skillama.model.PracticeAttempt;
import com.prwatech.skillama.model.PracticeProblem;
import com.prwatech.skillama.model.PracticeUserProgress;
import com.prwatech.skillama.repository.PracticeAttemptRepository;
import com.prwatech.skillama.repository.PracticeProblemRepository;
import com.prwatech.skillama.repository.PracticeUserProgressRepository;
import com.prwatech.skillama.util.IndiaTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Coding Practice Session: serve bank problems and judge via Lambda compare-only.
 * AI never grades learner code.
 */
@Service
@RequiredArgsConstructor
public class PracticeService {

    public static final int SOLUTION_UNLOCK_FAILS = 2;

    public static final int MAX_HINTS_PER_DAY = 3;

    private final PracticeProblemRepository problemRepository;
    private final PracticeUserProgressRepository progressRepository;
    private final PracticeAttemptRepository attemptRepository;
    private final CompilerSandboxService compilerSandboxService;
    private final CourseRepositoryLookup courseLookup;
    private final SkillamaAiClient skillamaAiClient;
    private final com.prwatech.skillama.repository.SkillamaUserRepository userRepository;
    private final com.prwatech.skillama.repository.CourseRepository courseRepository;

    /** Thin adapter so we don't hard-fail if course catalog wiring differs in tests. */
    @org.springframework.stereotype.Component
    @RequiredArgsConstructor
    public static class CourseRepositoryLookup {
        private final com.prwatech.skillama.repository.CourseRepository courseRepository;

        public String resolveCompilerLanguage(String courseId) {
            if (!StringUtils.hasText(courseId)
                    || com.prwatech.skillama.util.PracticeBanks.isGlobal(courseId)) {
                return "python";
            }
            return courseRepository.findById(courseId)
                    .map(c -> {
                        String lang = c.getCompilerLanguage();
                        if (StringUtils.hasText(lang) && !"auto".equalsIgnoreCase(lang.trim())) {
                            return lang.trim().toLowerCase(Locale.ROOT);
                        }
                        String name = c.getName() != null ? c.getName() : "";
                        return CompilerCatalog.resolve(null, name).languageId() != null
                                ? CompilerCatalog.resolve(null, name).languageId()
                                : "python";
                    })
                    .orElse("python");
        }
    }

    public List<Map<String, Object>> listTopics(String courseId) {
        Map<String, Long> counts = new HashMap<>();
        for (PracticeProblem p : problemRepository.findByCourseId(courseId)) {
            if (!isLearnerVisible(p) || p.getTopicTags() == null) continue;
            for (String tag : p.getTopicTags()) {
                if (!StringUtils.hasText(tag)) continue;
                counts.merge(tag.trim(), 1L, Long::sum);
            }
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> Map.<String, Object>of("tag", e.getKey(), "count", e.getValue()))
                .collect(Collectors.toList());
    }

    public List<Map<String, Object>> listProblems(String userId, String courseId, String tag, String difficulty, String q) {
        String qLower = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<PracticeProblem> all = problemRepository.findByCourseId(courseId);
        List<Map<String, Object>> out = new ArrayList<>();
        for (PracticeProblem p : all) {
            if (!isLearnerVisible(p)) {
                continue;
            }
            if (StringUtils.hasText(tag) && (p.getTopicTags() == null || p.getTopicTags().stream()
                    .noneMatch(t -> tag.equalsIgnoreCase(t)))) {
                continue;
            }
            if (StringUtils.hasText(difficulty) && (p.getDifficulty() == null
                    || !difficulty.equalsIgnoreCase(p.getDifficulty()))) {
                continue;
            }
            if (!qLower.isEmpty() && (p.getTitle() == null || !p.getTitle().toLowerCase(Locale.ROOT).contains(qLower))) {
                continue;
            }
            PracticeUserProgress progress = progressRepository.findByUserIdAndProblemId(userId, p.getId()).orElse(null);
            Map<String, Object> row = new HashMap<>();
            row.put("id", p.getId());
            row.put("title", p.getTitle());
            row.put("difficulty", p.getDifficulty());
            row.put("topicTags", p.getTopicTags());
            row.put("status", progress != null && progress.getStatus() != null ? progress.getStatus() : "unsolved");
            row.put("solutionViewed", progress != null && Boolean.TRUE.equals(progress.getSolutionViewed()));
            out.add(row);
        }
        return out;
    }

    /** Null or true is live. False is hidden from learners and kept in the bank. */
    public static boolean isLearnerVisible(PracticeProblem problem) {
        return problem != null
                && (problem.getLearnerVisible() == null || Boolean.TRUE.equals(problem.getLearnerVisible()));
    }

    private PracticeProblem requireLearnerProblem(String problemId) {
        PracticeProblem problem = problemRepository.findById(problemId)
                .orElseThrow(() -> new IllegalArgumentException("Problem not found"));
        if (!isLearnerVisible(problem)) {
            throw new IllegalArgumentException("Problem not found");
        }
        return problem;
    }

    public Map<String, Object> getProblem(String userId, String problemId) {
        PracticeProblem p = requireLearnerProblem(problemId);
        PracticeUserProgress progress = progressRepository.findByUserIdAndProblemId(userId, problemId).orElse(null);
        Map<String, Object> dto = new HashMap<>();
        dto.put("id", p.getId());
        dto.put("courseId", p.getCourseId());
        dto.put("title", p.getTitle());
        dto.put("difficulty", p.getDifficulty());
        dto.put("topicTags", p.getTopicTags());
        dto.put("languages", p.getPublishedLanguages() != null && !p.getPublishedLanguages().isEmpty()
                ? p.getPublishedLanguages() : p.getLanguages());
        dto.put("statementMd", p.getStatementMd());
        dto.put("constraints", p.getConstraints());
        dto.put("ioSpec", p.getIoSpec());
        dto.put("timeLimitMs", p.getTimeLimitMs());
        dto.put("starterCode", p.getStarterCode());
        dto.put("visibleTests", toClientVisibleTests(p.getVisibleTests()));
        dto.put("hiddenCaseCount", p.getHiddenTests() != null ? p.getHiddenTests().size() : 0);
        dto.put("status", progress != null && progress.getStatus() != null ? progress.getStatus() : "unsolved");
        dto.put("solutionViewed", progress != null && Boolean.TRUE.equals(progress.getSolutionViewed()));
        dto.put("failedSubmitCount", progress != null && progress.getFailedSubmitCount() != null
                ? progress.getFailedSubmitCount() : 0);
        dto.put("draftCode", progress != null ? progress.getDraftCode() : null);
        dto.put("draftLanguage", progress != null ? progress.getDraftLanguage() : null);
        dto.put("solutionUnlocked", isSolutionUnlocked(progress));
        return dto;
    }

    public void saveDraft(String userId, String problemId, String code, String language) {
        requireLearnerProblem(problemId);
        PracticeUserProgress progress = progressRepository.findByUserIdAndProblemId(userId, problemId)
                .orElseGet(() -> PracticeUserProgress.builder()
                        .userId(userId)
                        .problemId(problemId)
                        .status("unsolved")
                        .failedSubmitCount(0)
                        .hintCount(0)
                        .solutionViewed(false)
                        .build());
        progress.setDraftCode(code);
        progress.setDraftLanguage(language);
        progress.setLastAttemptAt(IndiaTime.now());
        progressRepository.save(progress);
    }

    public Map<String, Object> runOrSubmit(
            String userId,
            String problemId,
            String code,
            String language,
            boolean submit,
            String idempotencyKey) {
        PracticeProblem problem = requireLearnerProblem(problemId);
        if (submit && StringUtils.hasText(idempotencyKey)) {
            var existing = attemptRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
            if (existing.isPresent()) {
                return toAttemptResponse(existing.get(), false);
            }
        }
        if (!StringUtils.hasText(code)) {
            throw new IllegalArgumentException("code is required");
        }
        String lang = StringUtils.hasText(language) ? language.trim().toLowerCase(Locale.ROOT) : "python";
        CompilerCatalog.Profile profile = CompilerCatalog.resolve(lang, lang);
        if (profile.kind() == CompilerCatalog.Kind.NONE || profile.lambdaFamily() == null) {
            throw new IllegalArgumentException("Language is not supported for judging: " + lang);
        }
        String runtime = profile.select(null) != null ? profile.select(null).id() : null;
        if (runtime == null) {
            throw new IllegalArgumentException("No runtime for language: " + lang);
        }

        List<PracticeProblem.TestCase> suite = new ArrayList<>();
        if (problem.getVisibleTests() != null) {
            suite.addAll(problem.getVisibleTests());
        }
        int visibleCount = suite.size();
        if (submit && problem.getHiddenTests() != null) {
            suite.addAll(problem.getHiddenTests());
        }
        if (suite.isEmpty()) {
            throw new IllegalArgumentException("Problem has no test cases");
        }

        List<Map<String, Object>> cases = new ArrayList<>();
        for (int i = 0; i < suite.size(); i++) {
            PracticeProblem.TestCase tc = suite.get(i);
            Map<String, Object> c = new HashMap<>();
            c.put("name", StringUtils.hasText(tc.getName()) ? tc.getName() : ("case_" + (i + 1)));
            c.put("input", tc.getInput() != null ? tc.getInput() : "");
            c.put("expected", tc.getExpected() != null ? tc.getExpected() : "");
            cases.add(c);
        }

        CompilerSandboxService.JudgeResult judged = compilerSandboxService.judge(
                profile.lambdaFamily(), runtime, code, profile.preferPytest(), cases);

        PracticeUserProgress progress = progressRepository.findByUserIdAndProblemId(userId, problemId)
                .orElseGet(() -> PracticeUserProgress.builder()
                        .userId(userId)
                        .problemId(problemId)
                        .status("unsolved")
                        .failedSubmitCount(0)
                        .hintCount(0)
                        .solutionViewed(false)
                        .build());

        List<PracticeAttempt.CaseSummary> summaries = new ArrayList<>();
        if (judged.getCases() != null) {
            for (int i = 0; i < judged.getCases().size(); i++) {
                var c = judged.getCases().get(i);
                boolean hidden = submit && i >= visibleCount;
                summaries.add(PracticeAttempt.CaseSummary.builder()
                        .name(c.getName())
                        .verdict(c.getVerdict())
                        .actual(c.getActual())
                        .expected(c.getExpected())
                        .hidden(hidden)
                        .build());
            }
        }

        String aggregateVerdict = judged.getPassed() == judged.getTotal() && judged.getTotal() > 0
                ? "AC"
                : (judged.getCases() != null && !judged.getCases().isEmpty()
                        ? judged.getCases().get(judged.getCases().size() - 1).getVerdict()
                        : "RE");

        PracticeAttempt attempt = PracticeAttempt.builder()
                .userId(userId)
                .problemId(problemId)
                .mode(submit ? "submit" : "run")
                .code(code)
                .language(lang)
                .passed(judged.getPassed())
                .total(judged.getTotal())
                .verdict(aggregateVerdict)
                .cases(summaries)
                .idempotencyKey(submit ? idempotencyKey : null)
                .createdAt(IndiaTime.now())
                .build();
        attempt = attemptRepository.save(attempt);

        progress.setDraftCode(code);
        progress.setDraftLanguage(lang);
        progress.setLastAttemptAt(IndiaTime.now());
        if (!"solved".equals(progress.getStatus())) {
            progress.setStatus("attempted");
        }
        int best = progress.getBestPassed() != null ? progress.getBestPassed() : 0;
        progress.setBestPassed(Math.max(best, judged.getPassed()));

        if (submit) {
            if (judged.getPassed() == judged.getTotal() && judged.getTotal() > 0) {
                progress.setStatus("solved");
            } else {
                int fails = progress.getFailedSubmitCount() != null ? progress.getFailedSubmitCount() : 0;
                progress.setFailedSubmitCount(fails + 1);
            }
        }
        progressRepository.save(progress);

        return toAttemptResponse(attempt, isSolutionUnlocked(progress));
    }

    public Map<String, Object> requestHint(String userId, String problemId, String failingVisible) {
        PracticeProblem problem = requireLearnerProblem(problemId);
        PracticeUserProgress progress = progressRepository.findByUserIdAndProblemId(userId, problemId)
                .orElseGet(() -> PracticeUserProgress.builder()
                        .userId(userId)
                        .problemId(problemId)
                        .status("unsolved")
                        .failedSubmitCount(0)
                        .hintCount(0)
                        .solutionViewed(false)
                        .build());

        String day = IndiaTime.now().toLocalDate().toString();
        if (!day.equals(progress.getHintDayBucket())) {
            progress.setHintDayBucket(day);
            progress.setHintCount(0);
        }
        int used = progress.getHintCount() != null ? progress.getHintCount() : 0;
        if (used >= MAX_HINTS_PER_DAY) {
            throw new IllegalArgumentException("Hint limit reached for today (" + MAX_HINTS_PER_DAY + ")");
        }

        com.prwatech.skillama.model.User user = userRepository.findById(userId).orElse(null);
        String courseName = courseRepository.findById(problem.getCourseId())
                .map(c -> c.getName() != null ? c.getName() : "Course")
                .orElse("Course");
        int hintIndex = used + 1;
        var hintDto = skillamaAiClient.practiceHint(
                user, problem.getCourseId(), courseName, problem.getStatementMd(), failingVisible, hintIndex);
        progress.setHintCount(hintIndex);
        progress.setLastAttemptAt(IndiaTime.now());
        progressRepository.save(progress);

        Map<String, Object> out = new HashMap<>();
        out.put("hint", hintDto.getHint());
        out.put("hintIndex", hintIndex);
        out.put("hintsRemaining", Math.max(0, MAX_HINTS_PER_DAY - hintIndex));
        return out;
    }

    public Map<String, Object> unlockSolution(String userId, String problemId) {
        PracticeProblem problem = requireLearnerProblem(problemId);
        PracticeUserProgress progress = progressRepository.findByUserIdAndProblemId(userId, problemId)
                .orElseThrow(() -> new IllegalArgumentException("No progress yet — submit at least once"));
        if (!isSolutionUnlocked(progress)) {
            throw new IllegalArgumentException(
                    "Solution unlocks after " + SOLUTION_UNLOCK_FAILS + " failed submits or after solving");
        }
        progress.setSolutionViewed(true);
        progressRepository.save(progress);
        Map<String, Object> out = new HashMap<>();
        out.put("editorialMd", problem.getEditorialMd());
        out.put("referenceSolution", problem.getReferenceSolution());
        out.put("solutionViewed", true);
        return out;
    }

    public List<Map<String, Object>> listProgress(String userId) {
        return progressRepository.findByUserId(userId).stream().map(p -> {
            Map<String, Object> row = new HashMap<>();
            row.put("problemId", p.getProblemId());
            row.put("status", p.getStatus());
            row.put("solutionViewed", Boolean.TRUE.equals(p.getSolutionViewed()));
            row.put("failedSubmitCount", p.getFailedSubmitCount());
            row.put("bestPassed", p.getBestPassed());
            row.put("lastAttemptAt", p.getLastAttemptAt());
            return row;
        }).collect(Collectors.toList());
    }

    private static boolean isSolutionUnlocked(PracticeUserProgress progress) {
        if (progress == null) return false;
        if ("solved".equals(progress.getStatus())) return true;
        int fails = progress.getFailedSubmitCount() != null ? progress.getFailedSubmitCount() : 0;
        return fails >= SOLUTION_UNLOCK_FAILS;
    }

    private static List<Map<String, Object>> toClientVisibleTests(List<PracticeProblem.TestCase> tests) {
        if (tests == null) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        for (PracticeProblem.TestCase tc : tests) {
            Map<String, Object> m = new HashMap<>();
            m.put("name", tc.getName());
            m.put("input", tc.getInput());
            m.put("expected", tc.getExpected());
            m.put("explanation", tc.getExplanation());
            out.add(m);
        }
        return out;
    }

    private Map<String, Object> toAttemptResponse(PracticeAttempt attempt, boolean solutionUnlocked) {
        Map<String, Object> out = new HashMap<>();
        out.put("attemptId", attempt.getId());
        out.put("mode", attempt.getMode());
        out.put("passed", attempt.getPassed());
        out.put("total", attempt.getTotal());
        out.put("verdict", attempt.getVerdict());
        out.put("cases", attempt.getCases());
        out.put("solutionUnlocked", solutionUnlocked);
        return out;
    }
}
