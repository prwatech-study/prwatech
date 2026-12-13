package com.prwatech.skillama.service;

import com.prwatech.skillama.dto.GeneratedPracticeProblemDTO;
import com.prwatech.skillama.model.Course;
import com.prwatech.skillama.model.CourseCurriculum;
import com.prwatech.skillama.model.PracticeProblem;
import com.prwatech.skillama.model.User;
import com.prwatech.skillama.repository.CourseCurriculumRepository;
import com.prwatech.skillama.repository.CourseRepository;
import com.prwatech.skillama.repository.PracticeProblemRepository;
import com.prwatech.skillama.repository.SkillamaUserRepository;
import com.prwatech.skillama.util.IndiaTime;
import com.prwatech.skillama.util.PracticeBanks;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AI bank fill for Practice Session. Offline only — reference solution must
 * compare-pass all tests via Lambda before a problem is published.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PracticeBankService {

    private static final String[] DIFFICULTIES = {"easy", "medium", "hard"};
    private static final int MAX_PROBLEMS_PER_TOPIC = 2;
    /** Global DSA publishes Python always; Java is attached only when its reference also passes QA. */
    private static final List<String> GLOBAL_PUBLISH_LANGUAGES = List.of("python", "java");

    private final PracticeProblemRepository problemRepository;
    private final CourseRepository courseRepository;
    private final CourseCurriculumRepository curriculumRepository;
    private final SkillamaAiClient skillamaAiClient;
    private final CompilerSandboxService compilerSandboxService;
    private final SkillamaUserRepository userRepository;

    private final Set<String> regenerating = ConcurrentHashMap.newKeySet();

    /** Last finished regenerate summary per courseId (saved/rejected/finishedAt). */
    private final ConcurrentHashMap<String, Map<String, Object>> lastResults = new ConcurrentHashMap<>();

    public Map<String, Object> startRegenerate(String courseId, String actorUserId) {
        if (!StringUtils.hasText(courseId)) {
            throw new IllegalArgumentException("courseId is required");
        }
        if (!PracticeBanks.isGlobal(courseId) && courseRepository.findById(courseId).isEmpty()) {
            throw new IllegalArgumentException("Course not found");
        }
        if (!regenerating.add(courseId)) {
            throw new IllegalStateException(
                    PracticeBanks.isGlobal(courseId)
                            ? "A global practice bank regenerate is already running."
                            : "A practice bank regenerate is already running for this course.");
        }
        CompletableFuture.runAsync(() -> {
            try {
                doRegenerate(courseId, actorUserId);
            } catch (Exception e) {
                log.error("Practice bank regenerate failed for {}: {}", courseId, e.getMessage(), e);
                Map<String, Object> failed = new HashMap<>();
                failed.put("saved", 0);
                failed.put("rejected", 0);
                failed.put("error", e.getMessage() != null ? e.getMessage() : "regenerate failed");
                failed.put("finishedAt", IndiaTime.now().toString());
                lastResults.put(courseId, failed);
            } finally {
                regenerating.remove(courseId);
            }
        });
        return Map.of(
                "status", "started",
                "courseId", courseId,
                "bankKind", PracticeBanks.bankKindFor(courseId),
                "running", true);
    }

    /** Admin/owner poll: whether a bank fill is still running + published problem count. */
    public Map<String, Object> getStatus(String courseId) {
        if (!StringUtils.hasText(courseId)) {
            throw new IllegalArgumentException("courseId is required");
        }
        Map<String, Object> out = new HashMap<>();
        out.put("courseId", courseId);
        out.put("bankKind", PracticeBanks.bankKindFor(courseId));
        out.put("running", regenerating.contains(courseId));
        out.put("problemCount", problemRepository.findByCourseId(courseId).size());
        Map<String, Object> last = lastResults.get(courseId);
        if (last != null) {
            out.put("lastSaved", last.get("saved"));
            out.put("lastRejected", last.get("rejected"));
            out.put("lastFinishedAt", last.get("finishedAt"));
            if (last.get("error") != null) {
                out.put("lastError", last.get("error"));
            }
        }
        return out;
    }

    /**
     * Snapshot of in-flight and recently finished bank jobs (this JVM).
     * Lets Admin Practice show status after navigating away and returning.
     */
    public List<Map<String, Object>> listStatuses() {
        Set<String> ids = new LinkedHashSet<>();
        ids.addAll(regenerating);
        ids.addAll(lastResults.keySet());
        ids.add(PracticeBanks.GLOBAL_COURSE_ID);
        List<Map<String, Object>> out = new ArrayList<>();
        for (String id : ids) {
            out.add(getStatus(id));
        }
        return out;
    }

    private void doRegenerate(String courseId, String actorUserId) {
        User actor = StringUtils.hasText(actorUserId)
                ? userRepository.findById(actorUserId).orElse(null) : null;

        final String courseName;
        final String language;
        final List<String> topics;
        final boolean global = PracticeBanks.isGlobal(courseId);

        if (global) {
            courseName = "Global DSA Practice";
            language = "python";
            topics = Arrays.asList(PracticeBanks.GLOBAL_DSA_TOPICS);
        } else {
            Course course = courseRepository.findById(courseId)
                    .orElseThrow(() -> new IllegalArgumentException("Course not found"));
            courseName = course.getName() != null ? course.getName() : "Course";
            language = resolveLanguage(course);
            topics = new ArrayList<>();
            for (CourseCurriculum mod : curriculumRepository.findByCourseIdOrderByOrderAsc(courseId)) {
                if (StringUtils.hasText(mod.getModuleName())) {
                    topics.add(mod.getModuleName().trim());
                }
            }
            if (topics.isEmpty()) {
                topics.add("Basics");
            }
        }

        int saved = 0;
        int rejected = 0;
        String lastRejectReason = null;
        for (String topic : topics) {
            for (int i = 0; i < MAX_PROBLEMS_PER_TOPIC; i++) {
                String difficulty = DIFFICULTIES[i % DIFFICULTIES.length];
                try {
                    GeneratedPracticeProblemDTO draft = skillamaAiClient.generatePracticeProblem(
                            actor, courseId, courseName, topic, difficulty, language);
                    String rejectReason = validateAndSave(courseId, language, draft);
                    if (rejectReason == null) {
                        saved++;
                    } else {
                        rejected++;
                        lastRejectReason = rejectReason;
                        log.warn("Practice bank draft rejected course={} topic={} reason={}",
                                courseId, topic, rejectReason);
                    }
                } catch (Exception e) {
                    rejected++;
                    lastRejectReason = e.getMessage() != null ? e.getMessage() : "generate failed";
                    log.warn("Practice bank generate failed for course={} topic={}: {}",
                            courseId, topic, e.getMessage());
                }
            }
        }
        Map<String, Object> summary = new HashMap<>();
        summary.put("saved", saved);
        summary.put("rejected", rejected);
        summary.put("finishedAt", IndiaTime.now().toString());
        if (lastRejectReason != null && saved == 0) {
            summary.put("error", "All drafts rejected. Last reason: " + lastRejectReason);
        }
        lastResults.put(courseId, summary);
        log.info("Practice bank regenerate finished courseId={} bankKind={} saved={} rejected={}",
                courseId, PracticeBanks.bankKindFor(courseId), saved, rejected);
    }

    /** @return null when published; otherwise a short reject reason for logs/status. */
    private String validateAndSave(String courseId, String language, GeneratedPracticeProblemDTO draft) {
        if (draft == null || !StringUtils.hasText(draft.getTitle())) {
            return "missing title";
        }
        boolean global = PracticeBanks.isGlobal(courseId);
        List<String> requested = global ? GLOBAL_PUBLISH_LANGUAGES : List.of(language);

        List<Map<String, Object>> cases = new ArrayList<>();
        appendCases(cases, draft.getVisibleTests());
        appendCases(cases, draft.getHiddenTests());
        if (cases.size() < 2) {
            return "fewer than 2 test cases";
        }

        List<String> published = new ArrayList<>();
        Map<String, String> publishedRefs = new HashMap<>();
        Map<String, String> publishedStarters = new HashMap<>();
        for (String lang : requested) {
            String ref = referenceFor(draft, lang, !global);
            if (!StringUtils.hasText(ref)) {
                if (global && !"python".equals(lang)) {
                    log.warn("Practice bank skipping {} — no reference solution", lang);
                    continue;
                }
                return "missing referenceSolution for " + lang;
            }
            String fail = judgeReference(lang, ref, cases);
            if (fail == null) {
                published.add(lang);
                publishedRefs.put(lang, ref);
                String starter = draft.getStarterCode() != null ? draft.getStarterCode().get(lang) : null;
                publishedStarters.put(lang, StringUtils.hasText(starter) ? starter : "");
            } else if (global && !"python".equals(lang)) {
                log.warn("Practice bank Java QA skipped: {}", fail);
            } else {
                return fail;
            }
        }
        if (published.isEmpty() || (global && !published.contains("python"))) {
            return "python reference failed QA";
        }

        Set<String> tags = new LinkedHashSet<>();
        if (draft.getTopicTags() != null) {
            tags.addAll(draft.getTopicTags());
        }

        PracticeProblem problem = PracticeProblem.builder()
                .courseId(courseId)
                .bankKind(PracticeBanks.bankKindFor(courseId))
                .title(draft.getTitle().trim())
                .difficulty(StringUtils.hasText(draft.getDifficulty())
                        ? draft.getDifficulty().toLowerCase(Locale.ROOT) : "medium")
                .topicTags(new ArrayList<>(tags))
                .languages(new ArrayList<>(published))
                .publishedLanguages(new ArrayList<>(published))
                .statementMd(draft.getStatementMd())
                .constraints(draft.getConstraints())
                .ioSpec("stdin_stdout")
                .timeLimitMs(draft.getTimeLimitMs() != null ? draft.getTimeLimitMs() : 2000)
                .starterCode(publishedStarters)
                .visibleTests(toModelTests(draft.getVisibleTests()))
                .hiddenTests(toModelTests(draft.getHiddenTests()))
                .referenceSolution(publishedRefs)
                .editorialMd(draft.getEditorialMd())
                .learnerVisible(true)
                .generationStatus("published")
                .provenance(global
                        ? "ai_generate_practice_problem_global"
                        : "ai_generate_practice_problem")
                .generatedAt(IndiaTime.now())
                .build();
        problemRepository.save(problem);
        return null;
    }

    private static String referenceFor(GeneratedPracticeProblemDTO draft, String language, boolean allowFirst) {
        if (draft.getReferenceSolution() == null) {
            return null;
        }
        String ref = draft.getReferenceSolution().get(language);
        if (!StringUtils.hasText(ref) && allowFirst) {
            ref = draft.getReferenceSolution().values().stream().findFirst().orElse(null);
        }
        return ref;
    }

    /** @return null when the reference passes every case. */
    private String judgeReference(String language, String ref, List<Map<String, Object>> cases) {
        CompilerCatalog.Profile profile = CompilerCatalog.resolve(language, language);
        if (profile.kind() == CompilerCatalog.Kind.NONE || profile.lambdaFamily() == null) {
            return "unsupported language profile: " + language;
        }
        String runtime = profile.select(null) != null ? profile.select(null).id() : null;
        if (runtime == null) {
            return "no runtime for language: " + language;
        }
        CompilerSandboxService.JudgeResult judged;
        try {
            judged = compilerSandboxService.judge(
                    profile.lambdaFamily(), runtime, ref, profile.preferPytest(), cases);
        } catch (Exception e) {
            log.warn("Practice bank QA judge failed: {}", e.getMessage());
            return "judge error: " + e.getMessage();
        }
        if (judged.getPassed() == judged.getTotal() && judged.getTotal() > 0) {
            return null;
        }
        String detail = judged.getPassed() + "/" + judged.getTotal();
        if (judged.getTotal() == 0 && StringUtils.hasText(judged.getError())) {
            detail += "; " + judged.getError();
        } else if (judged.getCases() != null && !judged.getCases().isEmpty()) {
            var firstFail = judged.getCases().stream()
                    .filter(c -> c.getVerdict() != null && !"AC".equals(c.getVerdict()))
                    .findFirst()
                    .orElse(null);
            if (firstFail != null) {
                detail += "; first=" + firstFail.getVerdict()
                        + (StringUtils.hasText(firstFail.getError()) ? (" " + firstFail.getError()) : "");
            }
        }
        return language + " reference failed QA (" + detail + ")";
    }

    private static void appendCases(List<Map<String, Object>> out, List<GeneratedPracticeProblemDTO.TestCaseDTO> tests) {
        if (tests == null) return;
        for (int i = 0; i < tests.size(); i++) {
            GeneratedPracticeProblemDTO.TestCaseDTO tc = tests.get(i);
            Map<String, Object> c = new HashMap<>();
            c.put("name", StringUtils.hasText(tc.getName()) ? tc.getName() : ("case_" + (out.size() + 1)));
            c.put("input", tc.getInput() != null ? tc.getInput() : "");
            c.put("expected", tc.getExpected() != null ? tc.getExpected() : "");
            out.add(c);
        }
    }

    private static List<PracticeProblem.TestCase> toModelTests(List<GeneratedPracticeProblemDTO.TestCaseDTO> tests) {
        List<PracticeProblem.TestCase> out = new ArrayList<>();
        if (tests == null) return out;
        for (GeneratedPracticeProblemDTO.TestCaseDTO tc : tests) {
            out.add(PracticeProblem.TestCase.builder()
                    .name(tc.getName())
                    .input(tc.getInput())
                    .expected(tc.getExpected())
                    .explanation(tc.getExplanation())
                    .build());
        }
        return out;
    }

    private String resolveLanguage(Course course) {
        String lang = course.getCompilerLanguage();
        if (StringUtils.hasText(lang) && !"auto".equalsIgnoreCase(lang.trim())) {
            return lang.trim().toLowerCase(Locale.ROOT);
        }
        String name = course.getName() != null ? course.getName() : "";
        CompilerCatalog.Profile profile = CompilerCatalog.resolve(null, name);
        return profile.languageId() != null ? profile.languageId() : "python";
    }
}
