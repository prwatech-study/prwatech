package com.prwatech.skillama.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Progressive practice hint — never includes a full solution. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PracticeHintDTO implements AiGenerationUsage {
    private String hint;
    private String modelId;
    private int inputTokens;
    private int outputTokens;
    private int totalTokens;
}
