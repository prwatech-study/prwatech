package com.prwatech.skillama.service;

import com.prwatech.skillama.model.Organization;
import com.prwatech.skillama.model.OrganizationSecurity;
import com.prwatech.skillama.model.User;
import com.prwatech.skillama.repository.OrganizationRepository;
import com.prwatech.skillama.repository.SkillamaUserRepository;
import com.prwatech.skillama.repository.UserProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProctoringPolicyServiceTest {

    @Mock
    private SkillamaUserRepository userRepository;
    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private UserProfileRepository userProfileRepository;
    @Mock
    private PlatformProctoringDefaultsService platformProctoringDefaultsService;

    private ProctoringPolicyService service;

    @BeforeEach
    void setUp() {
        service = new ProctoringPolicyService(
                userRepository,
                organizationRepository,
                userProfileRepository,
                platformProctoringDefaultsService);
    }

    @Test
    void noOrgUsesPlatformDefaults() {
        when(platformProctoringDefaultsService.getSettings())
                .thenReturn(OrganizationSecurity.ProctoringSettings.builder().webcamEnabled(true).build());
        assertTrue(service.settingsForUser(null).isWebcamEnabled());
    }

    @Test
    void orgNotCustomizedUsesPlatformDefaults() {
        User user = new User();
        user.setId("u1");
        user.setOrganizationId("o1");
        Organization org = Organization.builder()
                .id("o1")
                .security(OrganizationSecurity.builder()
                        .proctoringCustomized(false)
                        .proctoring(OrganizationSecurity.ProctoringSettings.builder().webcamEnabled(false).build())
                        .build())
                .build();
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(organizationRepository.findById("o1")).thenReturn(Optional.of(org));
        when(platformProctoringDefaultsService.getSettings())
                .thenReturn(OrganizationSecurity.ProctoringSettings.builder().webcamEnabled(true).build());

        assertTrue(service.settingsForUser("u1").isWebcamEnabled());
    }

    @Test
    void orgCustomizedUsesOrgSettings() {
        User user = new User();
        user.setId("u1");
        user.setOrganizationId("o1");
        Organization org = Organization.builder()
                .id("o1")
                .security(OrganizationSecurity.builder()
                        .proctoringCustomized(true)
                        .proctoring(OrganizationSecurity.ProctoringSettings.builder().webcamEnabled(false).build())
                        .build())
                .build();
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(organizationRepository.findById("o1")).thenReturn(Optional.of(org));

        assertFalse(service.settingsForUser("u1").isWebcamEnabled());
    }
}
