package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.claim.AttachmentDtos.AttachmentResponse;
import com.kaungshanoo.claimdesk.storage.FileStorage;
import com.kaungshanoo.claimdesk.storage.StorageProperties;
import java.net.URI;
import java.time.Duration;
import org.springframework.stereotype.Component;

/**
 * Links to the photo previews the thumbnail Lambda makes. Only where it runs on the documents bucket
 * ({@code app.storage.thumbnails-enabled}): elsewhere, such as the free demo on Cloudflare R2, no previews exist,
 * so the API doesn't send links that could only fail.
 *
 * <p>Signing a link is computed locally, without a call to storage, so listing a claim's documents stays one
 * database query and no storage requests.
 */
@Component
class Thumbnails {

    /** Long enough to outlast a page left open while someone reads the claim. */
    static final Duration LINK_TTL = Duration.ofMinutes(15);

    private final FileStorage storage;
    private final boolean enabled;

    Thumbnails(FileStorage storage, StorageProperties properties) {
        this.storage = storage;
        this.enabled = properties.thumbnailsEnabled();
    }

    /** The document as the API shows it, with a preview link if it's a photo and previews exist here. */
    AttachmentResponse describe(Attachment attachment) {
        URI url = enabled
                ? attachment.thumbnailKey().map(key -> storage.presignView(key, LINK_TTL)).orElse(null)
                : null;
        return AttachmentResponse.from(attachment, url);
    }
}
