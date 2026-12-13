package com.prwatech.skillama.service;

import com.prwatech.skillama.model.Organization;
import com.prwatech.skillama.model.OrganizationSecurity;
import com.prwatech.skillama.model.User;
import com.prwatech.skillama.model.UserProfile;
import com.prwatech.skillama.repository.OrganizationRepository;
import com.prwatech.skillama.repository.SkillamaUserRepository;
import com.prwatech.skillama.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Map;

/** Resolve org proctoring flags + learner accommodations for assessment surfaces. */
@Service
@RequiredArgsConstructor
public class ProctoringPolicyService {

    private final SkillamaUserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final UserProfileRepository userProfileRepository;

    public OrganizationSecurity.ProctoringSettings settingsForUser(String userId) {
        if (!StringUtils.hasText(userId)) {
            return OrganizationSecurity.ProctoringSettings.builder().build();
        }
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || !StringUtils.hasText(user.getOrganizationId())) {
            return OrganizationSecurity.ProctoringSettings.builder().build();
        }
        Organization org = organizationRepository.findById(user.getOrganizationId()).orElse(null);
        if (org == null || org.getSecurity() == null || org.getSecurity().getProctoring() == null) {
            return OrganizationSecurity.ProctoringSettings.builder().build();
        }
        return org.getSecurity().getProctoring();
    }

    public UserProfile.AssessmentAccommodation accommodationForUser(String userId) {
        if (!StringUtils.hasText(userId)) {
            return UserProfile.AssessmentAccommodation.builder().build();
        }
        return userProfileRepository.findByUserId(userId)
                .map(p -> p.getAssessmentAccommodation() != null
                        ? p.getAssessmentAccommodation()
                        : UserProfile.AssessmentAccommodation.builder().build())
                .orElse(UserProfile.AssessmentAccommodation.builder().build());
    }

    /** Learner-safe policy payload for exam/quiz clients. */
    public Map<String, Object> learnerPolicy(String userId) {
        OrganizationSecurity.ProctoringSettings s = settingsForUser(userId);
        UserProfile.AssessmentAccommodation a = accommodationForUser(userId);
        boolean webcam = s.isWebcamEnabled() && !a.isWaiveWebcam();
        Map<String, Object> out = new HashMap<>();
        out.put("webcamEnabled", webcam);
        out.put("blockMultiMonitor", s.isBlockMultiMonitor());
        out.put("sebRequired", s.isSebRequired());
        out.put("faceHeuristics", s.isFaceHeuristics());
        out.put("ambientMic", s.isAmbientMic());
        out.put("videoCapture", s.isVideoCapture());
        out.put("disableGuestFullProctoring", s.isDisableGuestFullProctoring());
        out.put("waiveWebcam", a.isWaiveWebcam());
        out.put("extraTimeMinutes", a.getExtraTimeMinutes() != null ? a.getExtraTimeMinutes() : 0);
        out.put("maxFocusViolations", a.getMaxFocusViolations());
        return out;
    }
}
