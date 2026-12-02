package com.kaungshanoo.claimdesk.claim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kaungshanoo.claimdesk.ApiTestSupport;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;
import com.kaungshanoo.claimdesk.storage.StorageProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

/** Uploads go through real signed URLs to a moto S3 emulator, exactly as a browser would send them. */
class AttachmentIntegrationTests extends ApiTestSupport {

    static final HttpClient http = HttpClient.newHttpClient();
    static final byte[] PDF = "%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
    static final byte[] FAKE_PDF = "MZ\u0090 this is really a program".getBytes(StandardCharsets.ISO_8859_1);

    // A PNG as far as the server's check goes: the signature, then anything
    static final byte[] PNG = "\u0089PNG\r\n\u001a\n not really pixels".getBytes(StandardCharsets.ISO_8859_1);

    @Autowired
    S3Client s3;

    @Autowired
    StorageProperties storage;

    String customer;
    String claimId;

    void newClaim() throws Exception {
        customer = newCustomerToken();
        String json = """
                {"type": "PROPERTY", "incidentDate": "%s", "amountClaimed": 3200,
                 "description": "A burst pipe flooded the kitchen floor overnight."}
                """.formatted(LocalDate.now().minusDays(3));
        claimId = JsonPath.read(postJson("/api/claims", json, customer)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    ResultActions requestUpload(String token, String fileName, String contentType, long size) throws Exception {
        return postJson("/api/claims/" + claimId + "/attachments", """
                {"fileName": "%s", "contentType": "%s", "sizeBytes": %d}
                """.formatted(fileName, contentType, size), token);
    }

    /** Requests a link, PUTs the bytes like a browser, and returns the attachment id. */
    String upload(String fileName, String contentType, byte[] bytes) throws Exception {
        String ticket = requestUpload(customer, fileName, contentType, bytes.length)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var put = HttpRequest.newBuilder(URI.create(JsonPath.read(ticket, "$.url")))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes));
        Map<String, String> headers = JsonPath.read(ticket, "$.headers");
        headers.forEach(put::header);
        assertThat(http.send(put.build(), HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
        return JsonPath.read(ticket, "$.attachmentId");
    }

    ResultActions complete(String token, String attachmentId) throws Exception {
        return postJson("/api/claims/" + claimId + "/attachments/" + attachmentId + "/complete", "", token);
    }

    ResultActions getAs(String token, String path) throws Exception {
        return mvc.perform(get(path).header("Authorization", "Bearer " + token));
    }

    @Test
    void aCustomerUploadsAPdfThatTheAdjusterCanDownload() throws Exception {
        newClaim();
        // A Windows path, escaped for JSON
        String id = upload("C:\\\\Users\\\\ana\\\\plumber-invoice.pdf", "application/pdf", PDF);

        complete(customer, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileName").value("plumber-invoice.pdf"))
                .andExpect(jsonPath("$.sizeBytes").value(PDF.length));

        getAs(adjusterToken(), "/api/claims/" + claimId)
                .andExpect(jsonPath("$.documents.length()").value(1))
                .andExpect(jsonPath("$.documents[0].uploadedBy").value("Test User"))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[1].kind").value("DOCUMENT_ADDED"))
                .andExpect(jsonPath("$.history[1].note").value("plumber-invoice.pdf"))
                .andExpect(jsonPath("$.history[1].actor.fullName").value("Test User"));

        String link = getAs(adjusterToken(), "/api/claims/" + claimId + "/attachments/" + id + "/download")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var download = http.send(HttpRequest.newBuilder(URI.create(JsonPath.read(link, "$.url"))).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(download.statusCode()).isEqualTo(200);
        assertThat(download.body()).isEqualTo(PDF);
        assertThat(download.headers().firstValue("Content-Disposition")).hasValueSatisfying(
                v -> assertThat(v).contains("plumber-invoice.pdf"));
    }

    @Test
    void aProgramDisguisedAsAPdfIsRejectedAndDeleted() throws Exception {
        newClaim();
        String id = upload("invoice.pdf", "application/pdf", FAKE_PDF);

        complete(customer, id)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("This file isn't a real PDF, so it was removed"));

        getAs(customer, "/api/claims/" + claimId)
                .andExpect(jsonPath("$.documents.length()").value(0))
                .andExpect(jsonPath("$.history.length()").value(1));
        getAs(customer, "/api/claims/" + claimId + "/attachments/" + id + "/download")
                .andExpect(status().isNotFound());
    }

    @Test
    void theUploadLinkLocksInTheDeclaredTypeAndSize() throws Exception {
        newClaim();
        String ticket = requestUpload(customer, "photo.png", "image/png", 1234)
                .andReturn().getResponse().getContentAsString();

        // Real S3 refuses an upload whose type or size differs from what was signed. (The moto emulator doesn't
        // check signatures, so this asserts what gets signed; the byte check on completion covers both anyway.)
        String url = JsonPath.read(ticket, "$.url");
        assertThat(url).contains("X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost");
        assertThat(JsonPath.<String>read(ticket, "$.headers['content-type']")).isEqualTo("image/png");
    }

    @Test
    void completingBeforeUploadingIsAConflict() throws Exception {
        newClaim();
        String ticket = requestUpload(customer, "receipt.pdf", "application/pdf", 1000)
                .andReturn().getResponse().getContentAsString();

        complete(customer, JsonPath.read(ticket, "$.attachmentId"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The file hasn't finished uploading yet"));
    }

    @Test
    void onlyPdfPngAndJpegUpTo10MbAreAccepted() throws Exception {
        newClaim();
        requestUpload(customer, "virus.exe", "application/x-msdownload", 1000)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.contentType").value("must be a PDF, PNG or JPEG file"));
        requestUpload(customer, "huge.pdf", "application/pdf", 11L * 1024 * 1024)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.sizeBytes").value("must be 10 MB or smaller"));
    }

    @Test
    void otherCustomersAndAdjustersCannotUpload() throws Exception {
        newClaim();
        requestUpload(newCustomerToken(), "receipt.pdf", "application/pdf", 100).andExpect(status().isNotFound());
        requestUpload(adjusterToken(), "receipt.pdf", "application/pdf", 100).andExpect(status().isForbidden());
    }

    @Test
    void otherCustomersCannotDownload() throws Exception {
        newClaim();
        String id = upload("receipt.pdf", "application/pdf", PDF);
        complete(customer, id).andExpect(status().isOk());

        getAs(newCustomerToken(), "/api/claims/" + claimId + "/attachments/" + id + "/download")
                .andExpect(status().isNotFound());
    }

    @Test
    void decidedClaimsTakeNoNewDocuments() throws Exception {
        newClaim();
        String adjuster = adjusterToken();
        postJson("/api/claims/" + claimId + "/transitions", "{\"status\": \"IN_REVIEW\"}", adjuster);
        postJson("/api/claims/" + claimId + "/transitions", "{\"status\": \"APPROVED\"}", adjuster)
                .andExpect(status().isOk());

        requestUpload(customer, "late.pdf", "application/pdf", 100)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Documents can't be added to a claim that has been decided"));
    }

    @Test
    void aClaimHoldsAtMostTenDocuments() throws Exception {
        newClaim();
        for (int i = 0; i < AttachmentService.MAX_PER_CLAIM; i++) {
            complete(customer, upload("page-" + i + ".pdf", "application/pdf", PDF)).andExpect(status().isOk());
        }

        requestUpload(customer, "one-too-many.pdf", "application/pdf", PDF.length)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("A claim can have at most 10 documents"));
    }

    @Test
    void storageKeysNeverContainTheFileName() throws Exception {
        newClaim();
        String ticket = requestUpload(customer, "../../secret.pdf", "application/pdf", PDF.length)
                .andReturn().getResponse().getContentAsString();

        String url = JsonPath.read(ticket, "$.url");
        assertThat(url).doesNotContain("secret").contains("/claims/" + claimId + "/");
        assertThat(Arrays.asList(url.split("\\?")[0].split("/"))).doesNotContain("..");
    }

    @Test
    void aPhotoLinksToThePreviewTheLambdaMade() throws Exception {
        newClaim();
        String id = upload("kitchen.png", "image/png", PNG);
        // What the thumbnail Lambda does after an upload, under the key it uses
        byte[] preview = "a small jpeg".getBytes(StandardCharsets.US_ASCII);
        s3.putObject(r -> r.bucket(storage.bucket()).key("thumbnails/claims/" + claimId + "/" + id + ".jpg")
                .contentType("image/jpeg"), RequestBody.fromBytes(preview));

        complete(customer, id).andExpect(jsonPath("$.thumbnailUrl").value(startsWith("http")));
        String detail = getAs(adjusterToken(), "/api/claims/" + claimId)
                .andReturn().getResponse().getContentAsString();

        var shown = http.send(HttpRequest.newBuilder(URI.create(JsonPath.read(detail, "$.documents[0].thumbnailUrl")))
                .build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(shown.statusCode()).isEqualTo(200);
        assertThat(shown.body()).isEqualTo(preview);
        // Shown in the page, not saved as a download
        assertThat(shown.headers().firstValue("Content-Disposition")).isEmpty();
    }

    @Test
    void pdfsHaveNoPreview() throws Exception {
        newClaim();
        complete(customer, upload("receipt.pdf", "application/pdf", PDF))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.thumbnailUrl").value(nullValue()));
    }

    ResultActions removeDocument(String token, String attachmentId) throws Exception {
        return mvc.perform(delete("/api/claims/" + claimId + "/attachments/" + attachmentId)
                .header("Authorization", "Bearer " + token));
    }

    boolean stored(String key) {
        return !s3.listObjectsV2(r -> r.bucket(storage.bucket()).prefix(key)).contents().isEmpty();
    }

    String storedPhotoWithPreview() throws Exception {
        String id = upload("kitchen.png", "image/png", PNG);
        complete(customer, id).andExpect(status().isOk());
        s3.putObject(r -> r.bucket(storage.bucket()).key(previewKey(id)), RequestBody.fromBytes(new byte[] {1}));
        return id;
    }

    String previewKey(String attachmentId) {
        return "thumbnails/claims/" + claimId + "/" + attachmentId + ".jpg";
    }

    @Test
    void theCustomerRemovesADocumentAndItsFileBeforeReviewStarts() throws Exception {
        newClaim();
        String id = storedPhotoWithPreview();
        String keep = upload("receipt.pdf", "application/pdf", PDF);
        complete(customer, keep).andExpect(status().isOk());

        removeDocument(customer, id).andExpect(status().isNoContent());

        getAs(customer, "/api/claims/" + claimId)
                .andExpect(jsonPath("$.documents.length()").value(1))
                .andExpect(jsonPath("$.documents[0].id").value(keep))
                // Submitted, two documents added, one removed
                .andExpect(jsonPath("$.history.length()").value(4))
                .andExpect(jsonPath("$.history[3].kind").value("DOCUMENT_REMOVED"))
                .andExpect(jsonPath("$.history[3].note").value("kitchen.png"))
                .andExpect(jsonPath("$.history[3].actor.role").value("CUSTOMER"));
        getAs(customer, "/api/claims/" + claimId + "/attachments/" + id + "/download")
                .andExpect(status().isNotFound());
        assertThat(stored("claims/" + claimId + "/" + id)).isFalse();
        assertThat(stored(previewKey(id))).isFalse();
        assertThat(stored("claims/" + claimId + "/" + keep)).isTrue();
    }

    @Test
    void documentsStayOnceReviewStarts() throws Exception {
        newClaim();
        String id = upload("receipt.pdf", "application/pdf", PDF);
        complete(customer, id).andExpect(status().isOk());
        postJson("/api/claims/" + claimId + "/transitions", "{\"status\": \"IN_REVIEW\"}", adjusterToken())
                .andExpect(status().isOk());

        removeDocument(customer, id)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Documents can be removed only before review starts, and this claim is in review"));
        assertThat(stored("claims/" + claimId + "/" + id)).isTrue();
    }

    @Test
    void onlyTheClaimsCustomerCanRemoveItsDocuments() throws Exception {
        newClaim();
        String id = upload("receipt.pdf", "application/pdf", PDF);
        complete(customer, id).andExpect(status().isOk());

        removeDocument(newCustomerToken(), id).andExpect(status().isNotFound());
        removeDocument(adjusterToken(), id).andExpect(status().isForbidden());
        getAs(customer, "/api/claims/" + claimId).andExpect(jsonPath("$.documents.length()").value(1));
    }

    @Test
    void deletingAClaimDeletesEveryFileItHad() throws Exception {
        newClaim();
        String photo = storedPhotoWithPreview();
        // An upload the customer started but never finished
        upload("half.pdf", "application/pdf", PDF);

        mvc.perform(delete("/api/claims/" + claimId).header("Authorization", "Bearer " + customer))
                .andExpect(status().isNoContent());

        // Nothing left under the claim's folder, finished or not, and no preview
        assertThat(stored("claims/" + claimId + "/")).isFalse();
        assertThat(stored(previewKey(photo))).isFalse();
    }
}
