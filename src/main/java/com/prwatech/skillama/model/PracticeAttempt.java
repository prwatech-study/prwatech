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

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "practice_attempts")
public class PracticeAttempt {

    @Id
    private String id;

    @Indexed
    private String userId;

    @Indexed
    private String problemId;

    /** run | submit */
    private String mode;
    private String code;
    private String language;
    private Integer passed;
    private Integer total;
    private String verdict;
    @Builder.Default
    private List<CaseSummary> cases = new ArrayList<>();
    private Integer timeMs;
    private String idempotencyKey;
    private LocalDateTime createdAt;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CaseSummary {
        private String name;
        private String verdict;
        /** Program output. Shown for locked cases. Input stays hidden. */
        private String actual;
        /** Expected output. Shown for locked cases, including a pass. */
        private String expected;
        private Boolean hidden;
    }
}