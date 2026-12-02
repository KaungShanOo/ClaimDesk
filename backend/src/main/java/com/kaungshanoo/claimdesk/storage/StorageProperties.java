package com.kaungshanoo.claimdesk.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where claim documents are stored. Locally {@code endpoint} points at the moto S3 emulator; in production it's
 * left blank so the SDK talks to AWS S3 with credentials from the environment. {@code thumbnailsEnabled} says the
 * thumbnail Lambda runs on this bucket, so photo previews exist to link to.
 */
@ConfigurationProperties("app.storage")
public record StorageProperties(
        String bucket,
        String region,
        String endpoint,
        String accessKey,
        String secretKey,
        boolean createBucket,
        boolean thumbnailsEnabled) {

    boolean usesCustomEndpoint() {
        return endpoint != null && !endpoint.isBlank();
    }
}
