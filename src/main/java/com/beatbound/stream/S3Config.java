package com.beatbound.stream;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.beatbound.config.BeatboundProperties;

import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Only created in S3 mode. Credentials come from the AWS default chain
 * (env vars, ~/.aws, or an IAM role), the same as the Node app.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "beatbound.storage", name = "use-local", havingValue = "false", matchIfMissing = true)
public class S3Config {

    @Bean(destroyMethod = "close")
    public S3Presigner s3Presigner(BeatboundProperties properties) {
        return S3Presigner.builder()
                .region(Region.of(properties.s3().region()))
                .build();
    }
}
