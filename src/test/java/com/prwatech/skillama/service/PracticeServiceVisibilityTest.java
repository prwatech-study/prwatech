package com.prwatech.skillama.service;

import com.prwatech.skillama.model.PracticeProblem;
import com.prwatech.skillama.repository.PracticeProblemRepository;
import com.prwatech.skillama.repository.PracticeUserProgressRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PracticeServiceVisibilityTest {

    @Mock
    private PracticeProblemRepository problemRepository;
    @Mock
    private PracticeUserProgressRepository progressRepository;

    @InjectMocks
    private PracticeService practiceService;

    @Test
    void listProblemsKeepsNullAndTrueAndOmitsHidden() {
        PracticeProblem unset = problem("unset", null);
        PracticeProblem live = problem("live", true);
        PracticeProblem hidden = problem("hidden", false);
        when(problemRepository.findByCourseId("c1")).thenReturn(List.of(unset, live, hidden));
        when(progressRepository.findByUserIdAndProblemId(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString())).thenReturn(Optional.empty());

        List<String> ids = practiceService.listProblems("user-1", "c1", null, null, null).stream()
                .map(row -> String.valueOf(row.get("id")))
                .toList();

        assertEquals(List.of("unset", "live"), ids);
    }

    @Test
    void getProblemRejectsHiddenWithTheSameErrorAsMissing() {
        when(problemRepository.findById("hidden"))
                .thenReturn(Optional.of(problem("hidden", false)));
        when(problemRepository.findById("missing")).thenReturn(Optional.empty());

        IllegalArgumentException hidden = assertThrows(
                IllegalArgumentException.class, () -> practiceService.getProblem("user-1", "hidden"));
        IllegalArgumentException missing = assertThrows(
                IllegalArgumentException.class, () -> practiceService.getProblem("user-1", "missing"));

        assertEquals("Problem not found", hidden.getMessage());
        assertEquals(missing.getMessage(), hidden.getMessage());
        assertTrue(PracticeService.isLearnerVisible(problem("legacy", null)));
    }

    private static PracticeProblem problem(String id, Boolean learnerVisible) {
        return PracticeProblem.builder()
                .id(id)
                .courseId("c1")
                .title(id)
                .learnerVisible(learnerVisible)
                .build();
    }
}
