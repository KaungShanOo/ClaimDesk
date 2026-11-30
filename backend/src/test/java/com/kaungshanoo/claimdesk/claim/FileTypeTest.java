package com.kaungshanoo.claimdesk.claim;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FileTypeTest {

    static final byte[] PDF_START = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
    static final byte[] PNG_START = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    static final byte[] JPEG_START = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F'};
    static final byte[] EXE_START = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0};

    @Test
    void realFilesMatchTheirType() {
        assertThat(FileType.PDF.matches(PDF_START)).isTrue();
        assertThat(FileType.PNG.matches(PNG_START)).isTrue();
        assertThat(FileType.JPEG.matches(JPEG_START)).isTrue();
    }

    @Test
    void aProgramRenamedToPdfDoesNotMatch() {
        assertThat(FileType.PDF.matches(EXE_START)).isFalse();
        assertThat(FileType.JPEG.matches(PNG_START)).isFalse();
    }

    @Test
    void tooFewBytesNeverMatch() {
        assertThat(FileType.PNG.matches(new byte[] {(byte) 0x89, 'P'})).isFalse();
    }

    @Test
    void onlyPdfPngAndJpegAreAccepted() {
        assertThat(FileType.fromContentType("APPLICATION/PDF")).contains(FileType.PDF);
        assertThat(FileType.fromContentType("image/gif")).isEmpty();
        assertThat(FileType.fromContentType("application/x-msdownload")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "receipt.pdf                 | receipt.pdf",
        "C:\\\\Users\\\\ana\\\\photo.jpg | photo.jpg",
        "../../etc/passwd            | passwd",
        "'   '                       | document",
    })
    void fileNamesLoseFoldersAndBlanks(String input, String expected) {
        assertThat(AttachmentService.cleanFileName(input)).isEqualTo(expected);
    }
}
