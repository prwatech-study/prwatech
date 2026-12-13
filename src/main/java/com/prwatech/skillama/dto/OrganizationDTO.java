package com.prwatech.skillama.dto;

import com.prwatech.skillama.model.OrganizationBranding;
import com.prwatech.skillama.model.OrganizationSecurity;
import com.prwatech.skillama.model.OrganizationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationDTO {
    private String id;
    private String name;
    private String slug;
    private String customDomain;
    private OrganizationStatus status;
    private String rootOwnerUserId;
    private String currentContractId;
    private String contactEmail;
    private String salesContactEmail;
    private String assetBucket;
    private OrganizationBranding branding;
    private List<String> allowedEmailDomains;
    private boolean requireSso;
    private boolean jitProvisioning;
    /** Effective proctoring (platform defaults or org override). */
    private OrganizationSecurity.ProctoringSettings proctoring;
    /** True when this org uses its own proctoring settings instead of platform defaults. */
    private boolean proctoringCustomized;
    /** Current platform defaults (for Org Security inherit UI). */
    private OrganizationSecurity.ProctoringSettings platformProctoringDefaults;
    private LocalDateTime createdAt;
    private int activeUserCount;
    private int maxSeats;
}
