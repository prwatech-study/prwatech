package com.prwatech.skillama.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * First-party still analyzer: brightness / near-empty frame heuristics.
 * Does not block submit — only produces riskFlags for admin review.
 * Swap for a vendor face detector later without changing the attempt API.
 */
@Service
@Slf4j
public class FaceHeuristicService {

    public Map<String, Object> analyzeJpeg(byte[] jpegBytes) {
        Map<String, Object> out = new HashMap<>();
        List<String> flags = new ArrayList<>();
        if (jpegBytes == null || jpegBytes.length == 0) {
            flags.add("snapshot_empty");
            out.put("riskFlags", flags);
            out.put("brightness", 0);
            return out;
        }
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(jpegBytes));
            if (img == null) {
                flags.add("snapshot_unreadable");
                out.put("riskFlags", flags);
                return out;
            }
            int step = Math.max(1, Math.min(img.getWidth(), img.getHeight()) / 64);
            long sum = 0;
            int count = 0;
            for (int y = 0; y < img.getHeight(); y += step) {
                for (int x = 0; x < img.getWidth(); x += step) {
                    int rgb = img.getRGB(x, y);
                    int r = (rgb >> 16) & 0xff;
                    int g = (rgb >> 8) & 0xff;
                    int b = rgb & 0xff;
                    sum += (r + g + b) / 3;
                    count++;
                }
            }
            double brightness = count > 0 ? (double) sum / count : 0;
            out.put("brightness", brightness);
            if (brightness < 18) {
                flags.add("no_face_dark");
            } else if (brightness > 245) {
                flags.add("no_face_overexposed");
            }
            // Placeholder for multi-face: brightness variance alone is weak; leave room for vendor swap.
            out.put("riskFlags", flags);
            return out;
        } catch (Exception e) {
            log.debug("Face heuristic failed: {}", e.getMessage());
            flags.add("snapshot_analyze_failed");
            out.put("riskFlags", flags);
            return out;
        }
    }
}
