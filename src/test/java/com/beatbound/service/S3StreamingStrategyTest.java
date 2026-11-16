package com.beatbound.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import com.beatbound.config.BeatboundProperties;

/** Presigning is a local signing operation, so this runs without network access or real credentials. */
class S3StreamingStrategyTest {

    private final S3Presigner presigner = S3Presigner.builder()
            .region(Region.US_EAST_1)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test-key", "test-secret")))
            .build();

    @AfterEach
    void close() {
        presigner.close();
    }

    private static BeatboundProperties props(String bucket) {
        return new BeatboundProperties(
                new BeatboundProperties.Storage(false, Path.of("songs")),
                new BeatboundProperties.S3(bucket, "us-east-1", Duration.ofHours(1)));
    }

    @Test
    void returnsPresignedUrlForSongKey() {
        var strategy = new S3StreamingStrategy(presigner, props("my-bucket"));

        Map<String, String> body = strategy.stream("1").getBody();

        assertThat(body).containsOnlyKeys("url");
        assertThat(body.get("url"))
                .contains("my-bucket")
                .contains("/1.mp3")
                .contains("X-Amz-Expires=3600");
    }

    @Test
    void cachesUrlPerSong() {
        var strategy = new S3StreamingStrategy(presigner, props("my-bucket"));

        String first = strategy.stream("1").getBody().get("url");
        String second = strategy.stream("1").getBody().get("url");
        String other = strategy.stream("2").getBody().get("url");

        assertThat(second).isSameAs(first);
        assertThat(other).isNotEqualTo(first);
    }

    @Test
    void failsFastWithoutBucket() {
        assertThatThrownBy(() -> new S3StreamingStrategy(presigner, props("")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("S3_BUCKET");
    }
}
