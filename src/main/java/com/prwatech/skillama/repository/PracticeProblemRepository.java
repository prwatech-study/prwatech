package com.prwatech.skillama.repository;

import com.prwatech.skillama.model.PracticeProblem;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface PracticeProblemRepository extends MongoRepository<PracticeProblem, String> {
    List<PracticeProblem> findByCourseId(String courseId);
}
