package com.prwatech.skillama.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Admin-set per-learner assessment accommodations. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateAssessmentAccommodationRequestDTO {
    private Boolean waiveWebcam;
    private Integer extraTimeMinutes;
    /** Null clears the override (use platform default). */
    private Integer maxFocusViolations;
    /** When true, clear maxFocusViolations even if the integer field is omitted. */
    private Boolean clearMaxFocusViolations;
}
