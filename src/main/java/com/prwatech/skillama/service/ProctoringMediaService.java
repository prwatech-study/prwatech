package com.prwatech.skillama.service;

import com.prwatech.skillama.model.AssessmentSnapshot;
import com.prwatech.skillama.repository.AssessmentSnapshotRepository;
import com.prwatech.skillama.util.IndiaTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Proctoring stills + video object keys. Media retained 90 days then purged.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProctoringMediaService {

    public static final int RETENTION_DAYS = 90;
    public static final int MAX_SNAPSHOT_BYTES = 350_000;

    private final AssessmentSnapshotRepository snapshotRepository;
    private final S3Client s3Client;
    private final FaceHeuristicService faceHeuristicService;

    @Value("${skillama.proctoring.s3-bucket:}")
    private String bucket;

    @Value("${aws.s3.region:ap-south-1}")
    private String region;

    public AssessmentSnapshot storeSnapshotJpeg(
            String attemptType, String attemptId, String userId, byte[] jpegBytes) {
        if (jpegBytes == null || jpegBytes.length == 0) {
            throw new IllegalArgumentException("empty snapshot");
        }
        if (jpegBytes.length > MAX_SNAPSHOT_BYTES) {
            throw new IllegalArgumentException("snapshot exceeds size cap");
        }
        LocalDateTime now = IndiaTime.now();
        String key = String.format(
                "proctoring/%s/%s/%s.jpg",
                attemptType, attemptId, UUID.randomUUID());
        if (StringUtils.hasText(bucket)) {
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .contentType("image/jpeg")
                            .build(),
                    RequestBody.fromBytes(jpegBytes));
        }
        // Soft risk signals for admin review — never blocks the learner submit path.
        try {
            faceHeuristicService.analyzeJpeg(jpegBytes);
        } catch (Exception e) {
            log.debug("Snapshot heuristic skipped: {}", e.getMessage());
        }
        AssessmentSnapshot snap = AssessmentSnapshot.builder()
                .attemptType(attemptType)
                .attemptId(attemptId)
                .userId(userId)
                .objectKey(key)
                .byteSize(jpegBytes.length)
                .capturedAt(now)
                .purgeAfter(now.plusDays(RETENTION_DAYS))
                .build();
        return snapshotRepository.save(snap);
    }

    public AssessmentSnapshot storeSnapshotBase64(
            String attemptType, String attemptId, String userId, String base64Jpeg) {
        if (!StringUtils.hasText(base64Jpeg)) {
            throw new IllegalArgumentException("image is required");
        }
        String raw = base64Jpeg.contains(",")
                ? base64Jpeg.substring(base64Jpeg.indexOf(',') + 1)
                : base64Jpeg;
        byte[] bytes = Base64.getDecoder().decode(raw);
        return storeSnapshotJpeg(attemptType, attemptId, userId, bytes);
    }

    public String putVideoChunk(String attemptType, String attemptId, byte[] chunk, String contentType) {
        if (!StringUtils.hasText(bucket)) {
            throw new IllegalStateException("Proctoring S3 bucket is not configured");
        }
        String key = String.format(
                "proctoring/%s/%s/video/%s.webm",
                attemptType, attemptId, UUID.randomUUID());
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType(contentType != null ? contentType : "video/webm")
                        .build(),
                RequestBody.fromBytes(chunk != null ? chunk : new byte[0]));
        return key;
    }

    public String signedGetUrl(String objectKey, Duration ttl) {
        if (!StringUtils.hasText(bucket) || !StringUtils.hasText(objectKey)) {
            return null;
        }
        try (S3Presigner presigner = S3Presigner.builder()
                .region(software.amazon.awssdk.regions.Region.of(region))
                .build()) {
            var get = software.amazon.awssdk.services.s3.model.GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build();
            return presigner.presignGetObject(GetObjectPresignRequest.builder()
                            .signatureDuration(ttl != null ? ttl : Duration.ofMinutes(15))
                            .getObjectRequest(get)
                            .build())
                    .url()
                    .toString();
        }
    }

    /** Delete snapshots past purgeAfter. Returns counts. */
    public Map<String, Object> purgeExpired() {
        LocalDateTime now = IndiaTime.now();
        List<AssessmentSnapshot> expired = snapshotRepository.findByPurgeAfterBefore(now);
        int deleted = 0;
        for (AssessmentSnapshot snap : expired) {
            try {
                if (StringUtils.hasText(bucket) && StringUtils.hasText(snap.getObjectKey())) {
                    s3Client.deleteObject(DeleteObjectRequest.builder()
                            .bucket(bucket)
                            .key(snap.getObjectKey())
                            .build());
                }
                snapshotRepository.delete(snap);
                deleted++;
            } catch (Exception e) {
                log.warn("Failed to purge snapshot {}: {}", snap.getId(), e.getMessage());
            }
        }
        Map<String, Object> out = new HashMap<>();
        out.put("purged", deleted);
        out.put("at", now.toString());
        return out;
    }
}
