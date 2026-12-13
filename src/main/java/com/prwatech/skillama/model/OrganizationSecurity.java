package com.prwatech.skillama.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrganizationSecurity {
    @Builder.Default
    private List<String> allowedEmailDomains = new ArrayList<>();
    @Builder.Default
    private boolean requireSso = false;
    @Builder.Default
    private boolean jitProvisioning = false;
    @Builder.Default
    private OrganizationPiiPolicy piiPolicy = new OrganizationPiiPolicy();

    @Builder.Default
    private ProctoringSettings proctoring = new ProctoringSettings();

    /**
     * When false, learners inherit {@link com.prwatech.skillama.model.PlatformProctoringDefaults}.
     * When true, {@link #proctoring} is used instead.
     */
    @Builder.Default
    private boolean proctoringCustomized = false;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrganizationPiiPolicy {
        @Builder.Default
        private boolean showPhoneToManagers = false;
    }

    /**
     * Org-level assessment integrity toggles. Product builds all capabilities;
     * flags turn media/SEB/ambient on for an organization.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProctoringSettings {
        @Builder.Default
        private boolean webcamEnabled = false;
        @Builder.Default
        private boolean blockMultiMonitor = false;
        @Builder.Default
        private boolean sebRequired = false;
        @Builder.Default
        private boolean faceHeuristics = false;
        @Builder.Default
        private boolean ambientMic = false;
        @Builder.Default
        private boolean videoCapture = false;
        /** When true, guest module quizzes stay light (copy-block only) or disabled. */
        @Builder.Default
        private boolean disableGuestFullProctoring = true;
    }
}
