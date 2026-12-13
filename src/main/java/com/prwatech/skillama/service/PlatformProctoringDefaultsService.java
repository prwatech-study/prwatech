package com.prwatech.skillama.service;

import com.prwatech.skillama.dto.PlatformProctoringDefaultsDTO;
import com.prwatech.skillama.model.OrganizationSecurity;
import com.prwatech.skillama.model.PlatformProctoringDefaults;
import com.prwatech.skillama.repository.PlatformProctoringDefaultsRepository;
import com.prwatech.skillama.util.IndiaTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PlatformProctoringDefaultsService {

    private final PlatformProctoringDefaultsRepository repository;
    private final AdminAuditService adminAuditService;

    public OrganizationSecurity.ProctoringSettings getSettings() {
        return copy(loadOrDefault().getSettings());
    }

    public PlatformProctoringDefaultsDTO getDto() {
        PlatformProctoringDefaults doc = loadOrDefault();
        return PlatformProctoringDefaultsDTO.builder()
                .settings(copy(doc.getSettings()))
                .updatedAt(doc.getUpdatedAt())
                .updatedBy(doc.getUpdatedBy())
                .build();
    }

    public PlatformProctoringDefaultsDTO update(
            OrganizationSecurity.ProctoringSettings body, String ownerUserId) {
        if (body == null) {
            throw new IllegalArgumentException("settings are required");
        }
        PlatformProctoringDefaults doc = loadOrDefault();
        doc.setId(PlatformProctoringDefaults.SINGLETON_ID);
        doc.setSettings(copy(body));
        doc.setUpdatedAt(IndiaTime.now());
        doc.setUpdatedBy(ownerUserId);
        PlatformProctoringDefaults saved = repository.save(doc);
        adminAuditService.log(
                ownerUserId,
                "PLATFORM_PROCTORING_DEFAULTS_UPDATE",
                "PlatformProctoringDefaults",
                PlatformProctoringDefaults.SINGLETON_ID,
                "Updated platform proctoring defaults",
                null);
        return PlatformProctoringDefaultsDTO.builder()
                .settings(copy(saved.getSettings()))
                .updatedAt(saved.getUpdatedAt())
                .updatedBy(saved.getUpdatedBy())
                .build();
    }

    private PlatformProctoringDefaults loadOrDefault() {
        return repository.findById(PlatformProctoringDefaults.SINGLETON_ID)
                .orElseGet(() -> {
                    PlatformProctoringDefaults defaults = new PlatformProctoringDefaults();
                    defaults.setId(PlatformProctoringDefaults.SINGLETON_ID);
                    defaults.setSettings(OrganizationSecurity.ProctoringSettings.builder().build());
                    return defaults;
                });
    }

    private static OrganizationSecurity.ProctoringSettings copy(
            OrganizationSecurity.ProctoringSettings src) {
        if (src == null) {
            return OrganizationSecurity.ProctoringSettings.builder().build();
        }
        return OrganizationSecurity.ProctoringSettings.builder()
                .webcamEnabled(src.isWebcamEnabled())
                .blockMultiMonitor(src.isBlockMultiMonitor())
                .sebRequired(src.isSebRequired())
                .faceHeuristics(src.isFaceHeuristics())
                .ambientMic(src.isAmbientMic())
                .videoCapture(src.isVideoCapture())
                .disableGuestFullProctoring(src.isDisableGuestFullProctoring())
                .build();
    }
}
