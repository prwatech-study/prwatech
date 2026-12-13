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

/** Proctoring still (JPEG). Admin-only; never returned on learner APIs. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "assessment_snapshots")
public class AssessmentSnapshot {

    @Id
    private String id;

    /** exam | module_quiz | interview */
    @Indexed
    private String attemptType;

    @Indexed
    private String attemptId;

    private String userId;
    private String objectKey;
    private Integer byteSize;
    private LocalDateTime capturedAt;
    private LocalDateTime purgeAfter;
}
