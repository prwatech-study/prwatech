package com.prwatech.skillama.repository;

import com.prwatech.skillama.model.PracticeUserProgress;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface PracticeUserProgressRepository extends MongoRepository<PracticeUserProgress, String> {
    Optional<PracticeUserProgress> findByUserIdAndProblemId(String userId, String problemId);

    List<PracticeUserProgress> findByUserId(String userId);
}
