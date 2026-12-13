package com.prwatech.skillama.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** AI-authored coding practice problem (bank fill). Validated via Lambda compare before publish. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeneratedPracticeProblemDTO implements AiGenerationUsage {
    private String title;
    private String difficulty;
    @Builder.Default
    private List<String> topicTags = new ArrayList<>();
    @Builder.Default
    private List<String> languages = new ArrayList<>();
    private String statementMd;
    private String constraints;
    private Integer timeLimitMs;
    @Builder.Default
    private Map<String, String> starterCode = new HashMap<>();
    @Builder.Default
    private List<TestCaseDTO> visibleTests = new ArrayList<>();
    @Builder.Default
    private List<TestCaseDTO> hiddenTests = new ArrayList<>();
    @Builder.Default
    private Map<String, String> referenceSolution = new HashMap<>();
    private String editorialMd;
    private String modelId;
    private int inputTokens;
    private int outputTokens;
    private int totalTokens;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TestCaseDTO {
        private String name;
        private String input;
        private String expected;
        private String explanation;
    }
}
