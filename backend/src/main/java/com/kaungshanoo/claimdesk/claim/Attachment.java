package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Entity
@Table(name = "attachments")
public class Attachment {

    // Assigned up front because the storage key is built from it before the row is saved
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claim_id")
    private Claim claim;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by")
    private User uploadedBy;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "storage_key", nullable = false, unique = true, length = 300)
    private String storageKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttachmentStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Attachment() {
        // for JPA
    }

    Attachment(Claim claim, User uploadedBy, String fileName, FileType type, long sizeBytes, Instant at) {
        this.id = UUID.randomUUID();
        this.claim = claim;
        this.uploadedBy = uploadedBy;
        this.fileName = fileName;
        this.contentType = type.contentType();
        this.sizeBytes = sizeBytes;
        // Never built from the file name, so names can't steer where files are stored
        this.storageKey = "claims/" + claim.getId() + "/" + id;
        this.status = AttachmentStatus.PENDING;
        this.createdAt = at;
    }

    void markAvailable() {
        this.status = AttachmentStatus.AVAILABLE;
    }

    void markRejected() {
        this.status = AttachmentStatus.REJECTED;
    }

    public UUID getId() {
        return id;
    }

    public Claim getClaim() {
        return claim;
    }

    public User getUploadedBy() {
        return uploadedBy;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getStorageKey() {
        return storageKey;
    }

    /**
     * Where the thumbnail Lambda saves this file's preview (lambda/thumbnails/src/handler.py), if it's a photo.
     * The Lambda makes previews asynchronously, so one may not exist yet, or ever, on storage without the Lambda.
     */
    Optional<String> thumbnailKey() {
        boolean photo = FileType.fromContentType(contentType).filter(FileType::isImage).isPresent();
        return photo ? Optional.of("thumbnails/" + storageKey + ".jpg") : Optional.empty();
    }

    public AttachmentStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
