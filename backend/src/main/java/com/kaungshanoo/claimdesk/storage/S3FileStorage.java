package com.kaungshanoo.claimdesk.storage;

import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Optional;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Component
class S3FileStorage implements FileStorage {

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    S3FileStorage(S3Client s3, S3Presigner presigner, StorageProperties properties) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = properties.bucket();
    }

    @Override
    public PresignedUpload presignUpload(String key, String contentType, long sizeBytes, Duration validFor) {
        // Content type and length are part of the signature, so the upload must match what was declared
        var presigned = presigner.presignPutObject(p -> p.signatureDuration(validFor)
                .putObjectRequest(r -> r.bucket(bucket).key(key).contentType(contentType).contentLength(sizeBytes)));
        var headers = new LinkedHashMap<String, String>();
        // Browsers set Host and Content-Length themselves and refuse to let scripts set them
        presigned.signedHeaders().forEach((name, values) -> {
            if (!name.equalsIgnoreCase("host") && !name.equalsIgnoreCase("content-length")) {
                headers.put(name, String.join(",", values));
            }
        });
        return new PresignedUpload(toUri(presigned.url()), headers);
    }

    @Override
    public URI presignDownload(String key, String fileName, Duration validFor) {
        String disposition = "attachment; filename=\"" + fileName.replace("\"", "") + "\"";
        var presigned = presigner.presignGetObject(p -> p.signatureDuration(validFor)
                .getObjectRequest(r -> r.bucket(bucket).key(key).responseContentDisposition(disposition)));
        return toUri(presigned.url());
    }

    @Override
    public URI presignView(String key, Duration validFor) {
        var presigned = presigner.presignGetObject(
                p -> p.signatureDuration(validFor).getObjectRequest(r -> r.bucket(bucket).key(key)));
        return toUri(presigned.url());
    }

    @Override
    public Optional<Long> sizeOf(String key) {
        try {
            return Optional.of(s3.headObject(r -> r.bucket(bucket).key(key)).contentLength());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            // HEAD responses have no body, so a missing object can arrive as a plain 404
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public byte[] readStart(String key, int length) {
        return s3.getObject(r -> r.bucket(bucket).key(key).range("bytes=0-" + (length - 1)),
                        ResponseTransformer.toBytes())
                .asByteArray();
    }

    @Override
    public void delete(String key) {
        s3.deleteObject(r -> r.bucket(bucket).key(key));
    }

    private static URI toUri(java.net.URL url) {
        try {
            return url.toURI();
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
