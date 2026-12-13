package com.prwatech.skillama.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Incremental proctoring violation logged during an in-progress or just-finished exam session. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppendExamViolationRequestDTO {
    private String examSessionId;
    /** focus | fullscreen_exit | tab_hidden | blur | devtools | multi_monitor | snapshot_failed | … */
    private String type;
    private String meta;
}
