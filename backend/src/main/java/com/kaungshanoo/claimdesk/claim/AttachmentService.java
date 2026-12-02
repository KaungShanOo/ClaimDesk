package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.claim.AttachmentDtos.AttachmentResponse;
import com.kaungshanoo.claimdesk.claim.AttachmentDtos.DownloadLink;
import com.kaungshanoo.claimdesk.claim.AttachmentDtos.UploadRequest;
import com.kaungshanoo.claimdesk.claim.AttachmentDtos.UploadTicket;
import com.kaungshanoo.claimdesk.storage.FileStorage;
import com.kaungshanoo.claimdesk.user.UserRepository;
import com.kaungshanoo.claimdesk.web.CurrentUser;
import com.kaungshanoo.claimdesk.web.InvalidFieldException;
import com.kaungshanoo.claimdesk.web.NotFoundException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Claim documents. The browser uploads straight to storage with a short-lived signed link, then asks the server to
 * verify the file: the size must match and its first bytes must match the declared type, or it's deleted.
 */
@Service
public class AttachmentService {

    static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    static final int MAX_PER_CLAIM = 10;
    static final Duration UPLOAD_LINK_TTL = Duration.ofMinutes(10);
    static final Duration DOWNLOAD_LINK_TTL = Duration.ofMinutes(5);

    private final AttachmentRepository attachments;
    private final ClaimEventRepository events;
    private final ClaimService claims;
    private final UserRepository users;
    private final FileStorage storage;
    private final Thumbnails thumbnails;
    private final DeletedFiles deletedFiles;
    private final Clock clock;

    public AttachmentService(
            AttachmentRepository attachments,
            ClaimEventRepository events,
            ClaimService claims,
            UserRepository users,
            FileStorage storage,
            Thumbnails thumbnails,
            DeletedFiles deletedFiles,
            Clock clock) {
        this.attachments = attachments;
        this.events = events;
        this.claims = claims;
        this.users = users;
        this.storage = storage;
        this.thumbnails = thumbnails;
        this.deletedFiles = deletedFiles;
        this.clock = clock;
    }

    /** Customers attach documents to their own open claims. */
    @Transactional
    public UploadTicket requestUpload(CurrentUser user, UUID claimId, UploadRequest request) {
        Claim claim = claims.findVisible(user, claimId);
        requireOpen(claim);
        FileType type = FileType.fromContentType(request.contentType())
                .orElseThrow(() -> new InvalidFieldException("contentType", "must be a PDF, PNG or JPEG file"));
        if (request.sizeBytes() > MAX_SIZE_BYTES) {
            throw new InvalidFieldException("sizeBytes", "must be 10 MB or smaller");
        }
        requireRoom(claim);

        var attachment = new Attachment(
                claim, users.getReferenceById(user.id()), cleanFileName(request.fileName()), type, request.sizeBytes(),
                clock.instant());
        attachments.save(attachment);
        var upload = storage.presignUpload(attachment.getStorageKey(), type.contentType(), request.sizeBytes(), UPLOAD_LINK_TTL);
        return new UploadTicket(attachment.getId(), upload.url(), upload.headers(), clock.instant().plus(UPLOAD_LINK_TTL));
    }

    /**
     * Called after the browser's upload finishes. Verifies the stored file and makes it visible, noting it in the
     * claim's history, or deletes it.
     */
    @Transactional(noRollbackFor = InvalidUploadException.class)
    public AttachmentResponse complete(CurrentUser user, UUID claimId, UUID attachmentId) {
        Claim claim = claims.findVisible(user, claimId);
        Attachment attachment = attachments.findByIdAndClaimId(attachmentId, claim.getId())
                .filter(a -> a.getStatus() == AttachmentStatus.PENDING)
                .orElseThrow(() -> new NotFoundException("Upload not found"));
        requireOpen(claim);

        long stored = storage.sizeOf(attachment.getStorageKey())
                .orElseThrow(() -> new ClaimWorkflowException("The file hasn't finished uploading yet"));
        FileType type = FileType.fromContentType(attachment.getContentType()).orElseThrow();
        if (stored != attachment.getSizeBytes()) {
            reject(attachment, "The uploaded file doesn't match the expected size");
        }
        if (!type.matches(storage.readStart(attachment.getStorageKey(), FileType.SIGNATURE_LENGTH))) {
            reject(attachment, "This file isn't a real " + type.name() + ", so it was removed");
        }
        requireRoom(claim);
        attachment.markAvailable();
        events.save(claim.documentAdded(attachment.getUploadedBy(), attachment.getFileName(), clock.instant()));
        return thumbnails.describe(attachment);
    }

    /** Anyone who can see the claim can download its documents, through a link that expires in minutes. */
    @Transactional(readOnly = true)
    public DownloadLink download(CurrentUser user, UUID claimId, UUID attachmentId) {
        Claim claim = claims.findVisible(user, claimId);
        Attachment attachment = attachments.findByIdAndClaimId(attachmentId, claim.getId())
                .filter(a -> a.getStatus() == AttachmentStatus.AVAILABLE)
                .orElseThrow(() -> new NotFoundException("Document not found"));
        return new DownloadLink(
                storage.presignDownload(attachment.getStorageKey(), attachment.getFileName(), DOWNLOAD_LINK_TTL),
                clock.instant().plus(DOWNLOAD_LINK_TTL));
    }

    /**
     * The customer removes a document before review starts, noted in the claim's history. Its file goes once the
     * removal commits.
     */
    @Transactional
    public void delete(CurrentUser user, UUID claimId, UUID attachmentId) {
        Claim claim = claims.findVisible(user, claimId);
        Attachment attachment = attachments.findByIdAndClaimId(attachmentId, claim.getId())
                .filter(a -> a.getStatus() == AttachmentStatus.AVAILABLE)
                .orElseThrow(() -> new NotFoundException("Document not found"));
        claim.requireCustomerCanChange("Documents can be removed");
        attachments.delete(attachment);
        events.save(claim.documentRemoved(
                users.getReferenceById(user.id()), attachment.getFileName(), clock.instant()));
        deletedFiles.afterCommit(List.of(attachment));
    }

    private void reject(Attachment attachment, String reason) {
        storage.delete(attachment.getStorageKey());
        attachment.markRejected();
        throw new InvalidUploadException(reason);
    }

    private static void requireOpen(Claim claim) {
        if (claim.getStatus() == ClaimStatus.APPROVED || claim.getStatus() == ClaimStatus.REJECTED) {
            throw new ClaimWorkflowException("Documents can't be added to a claim that has been decided");
        }
    }

    private void requireRoom(Claim claim) {
        if (attachments.countByClaimIdAndStatus(claim.getId(), AttachmentStatus.AVAILABLE) >= MAX_PER_CLAIM) {
            throw new ClaimWorkflowException("A claim can have at most " + MAX_PER_CLAIM + " documents");
        }
    }

    /** Keeps only the name itself (no folders), without control characters, at a sensible length. */
    static String cleanFileName(String name) {
        String base = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        String clean = base.replaceAll("[\\p{Cntrl}\"]", "").trim();
        if (clean.length() > 200) {
            clean = clean.substring(clean.length() - 200);
        }
        return clean.isEmpty() ? "document" : clean;
    }

    /** A stored file that failed verification; it has already been deleted. */
    public static class InvalidUploadException extends RuntimeException {
        public InvalidUploadException(String message) {
            super(message);
        }
    }
}
