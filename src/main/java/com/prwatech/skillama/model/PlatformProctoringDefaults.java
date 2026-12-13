package com.prwatech.skillama.model;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * Singleton platform defaults for assessment proctoring.
 * Orgs inherit these unless {@link OrganizationSecurity#isProctoringCustomized()}.
 */
@Data
@Document(collection = "platform_proctoring_defaults")
public class PlatformProctoringDefaults {
    public static final String SINGLETON_ID = "PLATFORM_PROCTORING_DEFAULTS";

    @Id
    private String id = SINGLETON_ID;

    private OrganizationSecurity.ProctoringSettings settings =
            OrganizationSecurity.ProctoringSettings.builder().build();

    private LocalDateTime updatedAt;
    private String updatedBy;
}
