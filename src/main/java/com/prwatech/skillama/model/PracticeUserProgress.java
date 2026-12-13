package com.prwatech.skillama.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "practice_user_progress")
@CompoundIndex(name = "user_problem", def = "{'userId': 1, 'problemId': 1}", unique = true)
public class PracticeUserProgress {

    @Id
    private String id;

    @Indexed
    private String userId;

    @Indexed
    private String problemId;

    /** unsolved | attempted | solved — independent of solutionViewed */
    private String status;

    private Integer failedSubmitCount;
    private Integer hintCount;
    private String hintDayBucket;
    /** Sticky once true. */
    private Boolean solutionViewed;
    private Integer bestPassed;
    private String draftCode;
    private String draftLanguage;
    private LocalDateTime lastAttemptAt;
}
