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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** AI-generated coding practice problem (course-scoped bank). Hidden tests never leave the server until unlock rules apply. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "practice_problems")
public class PracticeProblem {

    @Id
    private String id;

    @Indexed
    private String courseId;

    /** COURSE (default) or GLOBAL — derived from courseId sentinel when omitted. */
    private String bankKind;

    private String title;
    private String difficulty;
    @Builder.Default
    private List<String> topicTags = new ArrayList<>();
    @Builder.Default
    private List<String> languages = new ArrayList<>();
    @Builder.Default
    private List<String> publishedLanguages = new ArrayList<>();

    private String statementMd;
    private String constraints;
    /** v1 contract: stdin → stdout */
    @Builder.Default
    private String ioSpec = "stdin_stdout";
    private Integer timeLimitMs;

    @Builder.Default
    private Map<String, String> starterCode = new HashMap<>();

    @Builder.Default
    private List<TestCase> visibleTests = new ArrayList<>();

    @Builder.Default
    private List<TestCase> hiddenTests = new ArrayList<>();

    @Builder.Default
    private Map<String, String> referenceSolution = new HashMap<>();

    private String editorialMd;
    /**
     * Learner catalog visibility. Null and true stay live so existing problems
     * need no migration. False hides the problem from learners without deleting it.
     */
    private Boolean learnerVisible;
    private String generationStatus;
    private String contentHash;
    private String provenance;
    private LocalDateTime generatedAt;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TestCase {
        private String name;
        private String input;
        private String expected;
        private String explanation;
    }
}
