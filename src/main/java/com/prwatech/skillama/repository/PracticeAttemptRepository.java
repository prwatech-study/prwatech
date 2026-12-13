package com.prwatech.skillama.repository;

import com.prwatech.skillama.model.PracticeAttempt;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface PracticeAttemptRepository extends MongoRepository<PracticeAttempt, String> {
    List<PracticeAttempt> findByUserIdAndProblemIdOrderByCreatedAtDesc(String userId, String problemId);

    Optional<PracticeAttempt> findByUserIdAndIdempotencyKey(String userId, String idempotencyKey);
}
