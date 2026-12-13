package com.prwatech.skillama.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Daily purge of proctoring media past the 90-day retention window. */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProctoringRetentionJob {

    private final ProctoringMediaService proctoringMediaService;

    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Kolkata")
    public void purgeExpiredMedia() {
        try {
            Map<String, Object> result = proctoringMediaService.purgeExpired();
            log.info("Proctoring media purge: {}", result);
        } catch (Exception e) {
            log.error("Proctoring media purge failed: {}", e.getMessage(), e);
        }
    }
}
