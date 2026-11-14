package com.beatbound.config;

import java.nio.file.Path;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("beatbound")
public record BeatboundProperties(Storage storage, S3 s3) {

    public record Storage(boolean useLocal, Path localDir) {}

    public record S3(String bucket, String region, Duration urlTtl) {}
}
