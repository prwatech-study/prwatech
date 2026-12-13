package com.prwatech.skillama.repository;

import com.prwatech.skillama.model.AssessmentSnapshot;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AssessmentSnapshotRepository extends MongoRepository<AssessmentSnapshot, String> {
    List<AssessmentSnapshot> findByAttemptTypeAndAttemptId(String attemptType, String attemptId);

    List<AssessmentSnapshot> findByPurgeAfterBefore(LocalDateTime cutoff);
}
