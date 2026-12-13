package com.prwatech.skillama.dto;

import com.prwatech.skillama.model.OrganizationSecurity;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformProctoringDefaultsDTO {
    private OrganizationSecurity.ProctoringSettings settings;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
