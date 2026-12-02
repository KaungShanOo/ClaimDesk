package com.kaungshanoo.claimdesk.claim;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/claims/{claimId}/attachments")
@Tag(
        name = "Documents",
        description = "Photos and PDFs on a claim. The browser uploads straight to storage with a signed link, "
                + "then asks the API to verify the file.")
public class AttachmentController {

    private final AttachmentService attachments;

    public AttachmentController(AttachmentService attachments) {
        this.attachments = attachments;
    }

    /** Step 1: get a signed upload link. Only the customer who owns the claim can upload. */
    @Operation(
            summary = "Get a signed upload link",
            description = "Claim owner only. One PDF, PNG or JPEG of at most 10 MB. PUT the file to `url` with "
                    + "exactly the given `headers` within 10 minutes, then call complete.")
    @ApiResponse(responseCode = "201", description = "Upload link")
    @ApiResponse(responseCode = "400", description = "Unsupported type, or too large")
    @ApiResponse(responseCode = "403", description = "Not a customer")
    @ApiResponse(responseCode = "404", description = "No such claim, or it belongs to another customer")
    @ApiResponse(responseCode = "409", description = "The claim is decided, or already has the most documents allowed")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CUSTOMER')")
    UploadTicket requestUpload(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID claimId, @Valid @RequestBody UploadRequest request) {
        return attachments.requestUpload(CurrentUser.from(jwt), claimId, request);
    }

    /** Step 2, after the browser has PUT the file: verify it and make it visible. */
    @Operation(
            summary = "Verify an uploaded file and add it to the claim",
            description = "Checks the stored size and the file's first bytes against the declared type. A file "
                    + "that fails is deleted.")
    @ApiResponse(responseCode = "200", description = "The document, now on the claim")
    @ApiResponse(responseCode = "403", description = "Not a customer")
    @ApiResponse(responseCode = "404", description = "No such claim or upload")
    @ApiResponse(
            responseCode = "409",
            description = "The file hasn't arrived yet, the claim is decided, or it has the most documents allowed")
    @ApiResponse(responseCode = "422", description = "The file's size or contents don't match; it was deleted")
    @PostMapping("/{attachmentId}/complete")
    @PreAuthorize("hasRole('CUSTOMER')")
    AttachmentResponse complete(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID claimId, @PathVariable UUID attachmentId) {
        return attachments.complete(CurrentUser.from(jwt), claimId, attachmentId);
    }

    @Operation(
            summary = "Remove a document",
            description = "The claim's customer only, while the claim is `SUBMITTED`. The file is deleted from storage.")
    @ApiResponse(responseCode = "204", description = "Removed")
    @ApiResponse(responseCode = "403", description = "Not a customer")
    @ApiResponse(responseCode = "404", description = "No such claim or document")
    @ApiResponse(responseCode = "409", description = "Review has started")
    @DeleteMapping("/{attachmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('CUSTOMER')")
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID claimId, @PathVariable UUID attachmentId) {
        attachments.delete(CurrentUser.from(jwt), claimId, attachmentId);
    }

    @Operation(summary = "Get a download link", description = "Claim owner or adjusters. The link expires in 5 minutes.")
    @ApiResponse(responseCode = "200", description = "Download link")
    @ApiResponse(responseCode = "404", description = "No such claim or document")
    @GetMapping("/{attachmentId}/download")
    DownloadLink download(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID claimId, @PathVariable UUID attachmentId) {
        return attachments.download(CurrentUser.from(jwt), claimId, attachmentId);
    }
}
