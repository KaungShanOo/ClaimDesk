package com.kaungshanoo.claimdesk.claim;

import com.kaungshanoo.claimdesk.claim.AttachmentDtos.AttachmentResponse;
import com.kaungshanoo.claimdesk.claim.AttachmentDtos.DownloadLink;
import com.kaungshanoo.claimdesk.claim.AttachmentDtos.UploadRequest;
import com.kaungshanoo.claimdesk.claim.AttachmentDtos.UploadTicket;
import com.kaungshanoo.claimdesk.web.CurrentUser;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claims/{claimId}/attachments")
public class AttachmentController {

    private final AttachmentService attachments;

    public AttachmentController(AttachmentService attachments) {
        this.attachments = attachments;
    }

    /** Step 1: get a signed upload link. Only the customer who owns the claim can upload. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CUSTOMER')")
    UploadTicket requestUpload(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID claimId, @Valid @RequestBody UploadRequest request) {
        return attachments.requestUpload(CurrentUser.from(jwt), claimId, request);
    }

    /** Step 2, after the browser has PUT the file: verify it and make it visible. */
    @PostMapping("/{attachmentId}/complete")
    @PreAuthorize("hasRole('CUSTOMER')")
    AttachmentResponse complete(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID claimId, @PathVariable UUID attachmentId) {
        return attachments.complete(CurrentUser.from(jwt), claimId, attachmentId);
    }

    @GetMapping("/{attachmentId}/download")
    DownloadLink download(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID claimId, @PathVariable UUID attachmentId) {
        return attachments.download(CurrentUser.from(jwt), claimId, attachmentId);
    }
}
