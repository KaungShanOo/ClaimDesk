package com.kaungshanoo.claimdesk.storage;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/** Object storage for uploaded files. Uploads and downloads go straight between the browser and storage. */
public interface FileStorage {

    /** A short-lived URL the browser can PUT one file to, and the headers it must send with it. */
    PresignedUpload presignUpload(String key, String contentType, long sizeBytes, Duration validFor);

    /** A short-lived URL that downloads the file under the given name. */
    URI presignDownload(String key, String fileName, Duration validFor);

    /** A short-lived URL that shows the file in the page (for example in an {@code <img>}), rather than saving it. */
    URI presignView(String key, Duration validFor);

    /** The stored object's size, or empty if nothing has been uploaded under this key. */
    Optional<Long> sizeOf(String key);

    /** The first bytes of a stored object, for checking what kind of file it really is. */
    byte[] readStart(String key, int length);

    void delete(String key);

    record PresignedUpload(URI url, Map<String, String> headers) {}
}
