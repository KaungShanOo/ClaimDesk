package com.kaungshanoo.claimdesk.claim;

import static org.assertj.core.api.Assertions.assertThat;

import com.kaungshanoo.claimdesk.storage.FileStorage;
import com.kaungshanoo.claimdesk.storage.StorageProperties;
import com.kaungshanoo.claimdesk.user.Role;
import com.kaungshanoo.claimdesk.user.User;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ThumbnailsTest {

    static final User CUSTOMER = new User("ana@example.com", "hash", "Ana", Role.CUSTOMER);
    static final Claim CLAIM = new Claim(
            "CLM-000001", CUSTOMER, ClaimType.PROPERTY, LocalDate.now(), "A burst pipe flooded the kitchen.",
            BigDecimal.TEN);

    /** Signs links by echoing the key, so tests can see which object a link points at. */
    static final FileStorage STORAGE = new FileStorage() {
        @Override
        public PresignedUpload presignUpload(String key, String contentType, long sizeBytes, Duration validFor) {
            throw new UnsupportedOperationException();
        }

        @Override
        public URI presignDownload(String key, String fileName, Duration validFor) {
            throw new UnsupportedOperationException();
        }

        @Override
        public URI presignView(String key, Duration validFor) {
            return URI.create("https://storage.example/" + key);
        }

        @Override
        public Optional<Long> sizeOf(String key) {
            throw new UnsupportedOperationException();
        }

        @Override
        public byte[] readStart(String key, int length) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void delete(String key) {
            throw new UnsupportedOperationException();
        }
    };

    static Thumbnails thumbnails(boolean enabled) {
        return new Thumbnails(STORAGE, new StorageProperties("bucket", "region", "", "", "", false, enabled));
    }

    static Attachment attachment(FileType type) {
        return new Attachment(CLAIM, CUSTOMER, "file", type, 100, Instant.now());
    }

    @Test
    void photosLinkToThePreviewKeyTheLambdaWrites() {
        var photo = attachment(FileType.JPEG);

        assertThat(thumbnails(true).describe(photo).thumbnailUrl())
                .hasToString("https://storage.example/thumbnails/" + photo.getStorageKey() + ".jpg");
        assertThat(thumbnails(true).describe(attachment(FileType.PNG)).thumbnailUrl()).isNotNull();
    }

    @Test
    void pdfsHaveNoPreview() {
        assertThat(thumbnails(true).describe(attachment(FileType.PDF)).thumbnailUrl()).isNull();
    }

    @Test
    void withoutTheLambdaNoPreviewLinksAreSent() {
        assertThat(thumbnails(false).describe(attachment(FileType.JPEG)).thumbnailUrl()).isNull();
    }
}
