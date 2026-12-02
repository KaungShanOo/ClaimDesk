package com.kaungshanoo.claimdesk.claim;

import java.util.Arrays;
import java.util.Optional;

/**
 * The file types customers may attach, each with the bytes every real file of that type starts with.
 * Checking those bytes catches files whose name or declared type lies about what they are.
 */
enum FileType {
    PDF("application/pdf", new byte[] {'%', 'P', 'D', 'F', '-'}),
    PNG("image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'}),
    JPEG("image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});

    /** Enough bytes to check any signature above. */
    static final int SIGNATURE_LENGTH = 8;

    private final String contentType;
    private final byte[] signature;

    FileType(String contentType, byte[] signature) {
        this.contentType = contentType;
        this.signature = signature;
    }

    String contentType() {
        return contentType;
    }

    /** Photos get a thumbnail; PDFs don't. */
    boolean isImage() {
        return this != PDF;
    }

    static Optional<FileType> fromContentType(String contentType) {
        return Arrays.stream(values()).filter(t -> t.contentType.equalsIgnoreCase(contentType)).findFirst();
    }

    boolean matches(byte[] start) {
        return start.length >= signature.length && Arrays.equals(start, 0, signature.length, signature, 0, signature.length);
    }
}
