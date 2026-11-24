package com.beatbound.service;

import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import com.beatbound.config.BeatboundProperties;

/**
 * Returns { "url": "<presigned S3 GET URL>" }. The client then plays the audio straight from S3,
 * which handles Range requests itself.
 *
 * URLs are cached per key until one minute before they expire, so repeat plays reuse the same
 * link (and the browser/CDN cache for it).
 */
@Component
@ConditionalOnProperty(prefix = "beatbound.storage", name = "use-local", havingValue = "false", matchIfMissing = true)
public class S3StreamingStrategy implements StreamingStrategy {

    private static final Logger log = LoggerFactory.getLogger(S3StreamingStrategy.class);
    private static final Duration EXPIRY_SAFETY_MARGIN = Duration.ofMinutes(1);

    private final S3Presigner presigner;
    private final String bucket;
    private final Duration urlTtl;
    private final Cache<String, String> urlCache;

    public S3StreamingStrategy(S3Presigner presigner, BeatboundProperties properties) {
        this.presigner = presigner;
        this.bucket = properties.s3().bucket();
        this.urlTtl = properties.s3().urlTtl();
        if (!StringUtils.hasText(bucket)) {
            throw new IllegalStateException(
                    "S3 mode needs S3_BUCKET to be set. To stream local files instead, set USE_LOCAL=true.");
        }
        Duration cacheTtl = urlTtl.compareTo(EXPIRY_SAFETY_MARGIN.multipliedBy(2)) > 0
                ? urlTtl.minus(EXPIRY_SAFETY_MARGIN)
                : urlTtl.dividedBy(2);
        this.urlCache = Caffeine.newBuilder()
                .expireAfterWrite(cacheTtl)
                .maximumSize(10_000)
                .build();
        log.info("Streaming strategy: S3 (bucket={}, region={}, links valid {}, reused for {}). "
                        + "Clients download the audio from S3 directly.",
                bucket, properties.s3().region(), urlTtl, cacheTtl);
    }

    @Override
    public ResponseEntity<Map<String, String>> stream(String id) {
        String key = id + ".mp3";
        String url = urlCache.getIfPresent(key);
        boolean reused = url != null;
        if (!reused) {
            url = urlCache.get(key, this::presign);
        }
        // Log where the link points, never the link itself: it works for anyone until it expires
        log.info("Streaming song {} from S3: s3://{}/{} ({} link)", id, bucket, key, reused ? "cached" : "new");
        return ResponseEntity.ok(Map.of("url", url));
    }

    private String presign(String key) {
        return presigner.presignGetObject(req -> req
                        .signatureDuration(urlTtl)
                        .getObjectRequest(get -> get.bucket(bucket).key(key)))
                .url()
                .toString();
    }
}
