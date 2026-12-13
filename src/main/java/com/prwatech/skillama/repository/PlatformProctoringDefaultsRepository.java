package com.prwatech.skillama.repository;

import com.prwatech.skillama.model.PlatformProctoringDefaults;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PlatformProctoringDefaultsRepository
        extends MongoRepository<PlatformProctoringDefaults, String> {
}
