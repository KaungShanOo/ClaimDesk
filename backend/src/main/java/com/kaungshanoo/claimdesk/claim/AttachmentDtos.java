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

    public record AttachmentResponse(
            UUID id, String fileName, String contentType, long sizeBytes, String uploadedBy, Instant uploadedAt) {
        static AttachmentResponse from(Attachment a) {
            return new AttachmentResponse(
                    a.getId(), a.getFileName(), a.getContentType(), a.getSizeBytes(), a.getUploadedBy().getFullName(),
                    a.getCreatedAt());
        }
    }

    /** Where and how the browser uploads the file: PUT the bytes to {@code url} with exactly these headers. */
    public record UploadTicket(UUID attachmentId, URI url, Map<String, String> headers, Instant expiresAt) {}

    public record DownloadLink(URI url, Instant expiresAt) {}
}
