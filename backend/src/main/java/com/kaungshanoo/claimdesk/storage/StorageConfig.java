package com.kaungshanoo.claimdesk.storage;

import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration
@EnableConfigurationProperties(StorageProperties.class)
class StorageConfig {

    private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

    @Bean(destroyMethod = "close")
    S3Client s3Client(StorageProperties props) {
        var builder = S3Client.builder().region(Region.of(props.region())).credentialsProvider(credentials(props));
        if (props.usesCustomEndpoint()) {
            // Emulators serve every bucket from one host, so address buckets by path, not subdomain
            builder.endpointOverride(URI.create(props.endpoint())).forcePathStyle(true);
        }
        return builder.build();
    }

    @Bean(destroyMethod = "close")
    S3Presigner s3Presigner(StorageProperties props) {
        var builder = S3Presigner.builder().region(Region.of(props.region())).credentialsProvider(credentials(props));
        if (props.usesCustomEndpoint()) {
            builder.endpointOverride(URI.create(props.endpoint()))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
        }
        return builder.build();
    }

    /** Local development only: creates the bucket in the emulator. Production buckets are created ahead of time. */
    @Bean
    ApplicationRunner createBucket(S3Client s3, StorageProperties props) {
        return args -> {
            if (props.createBucket() && s3.listBuckets().buckets().stream().noneMatch(b -> b.name().equals(props.bucket()))) {
                s3.createBucket(r -> r.bucket(props.bucket()));
                log.info("Created storage bucket {}", props.bucket());
            }
        };
    }

    private static AwsCredentialsProvider credentials(StorageProperties props) {
        if (props.usesCustomEndpoint()) {
            return StaticCredentialsProvider.create(AwsBasicCredentials.create(props.accessKey(), props.secretKey()));
        }
        return DefaultCredentialsProvider.builder().build();
    }
}
