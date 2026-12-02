package com.kaungshanoo.claimdesk.claim;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class AttachmentDtos {

    private AttachmentDtos() {}

    public record UploadRequest(@NotBlank String fileName, @NotBlank String contentType, @NotNull @Positive Long sizeBytes) {}

    /**
     * A document on a claim. {@code thumbnailUrl} is a short-lived signed link to a small JPEG preview, for photos
     * where thumbnails are enabled; it's null otherwise. The preview is made in the background after upload, so the
     * link can briefly (or, if the photo couldn't be read, always) return an error: show a plain icon then.
     */
    public record AttachmentResponse(
            UUID id,
            String fileName,
            String contentType,
            long sizeBytes,
            String uploadedBy,
            Instant uploadedAt,
            URI thumbnailUrl) {
        static AttachmentResponse from(Attachment a, URI thumbnailUrl) {
            return new AttachmentResponse(
                    a.getId(), a.getFileName(), a.getContentType(), a.getSizeBytes(), a.getUploadedBy().getFullName(),
                    a.getCreatedAt(), thumbnailUrl);
        }
    }

    /** Where and how the browser uploads the file: PUT the bytes to {@code url} with exactly these headers. */
    public record UploadTicket(UUID attachmentId, URI url, Map<String, String> headers, Instant expiresAt) {}

    public record DownloadLink(URI url, Instant expiresAt) {}
}
