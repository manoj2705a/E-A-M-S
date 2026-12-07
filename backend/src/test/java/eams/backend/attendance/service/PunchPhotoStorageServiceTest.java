package eams.backend.attendance.service;

import eams.backend.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class PunchPhotoStorageServiceTest {

    private static final Pattern UUID_STORAGE_KEY_PATTERN = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)$"
    );

    @TempDir
    Path storageTempDir;

    private PunchPhotoStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new PunchPhotoStorageService(storageTempDir.toString());
    }

    @Test
    void shouldStoreValidPngInTempDirWithUuidKeyAndReadBackIdenticalBytes() throws IOException {
        byte[] pngBytes = createTestImageBytes("png");
        MockMultipartFile upload = new MockMultipartFile(
                "photo",
                "../../client-provided-name.png",
                "image/png",
                pngBytes
        );

        PunchPhotoStorageService.StoredPhoto stored = storageService.store(upload);

        assertThat(stored.photoContentType()).isEqualTo("image/png");
        assertThat(stored.photoStorageKey())
                .matches(UUID_STORAGE_KEY_PATTERN)
                .endsWith(".png")
                .doesNotContain("/", "\\", "..");
        assertThat(Path.of(stored.photoStorageKey()).isAbsolute()).isFalse();

        Path storedFile = storageTempDir.resolve(stored.photoStorageKey());
        assertThat(Files.isRegularFile(storedFile)).isTrue();
        assertThat(storageService.read(stored.photoStorageKey())).isEqualTo(pngBytes);
    }

    @Test
    void shouldAcceptValidJpegAndPngFormats() throws IOException {
        byte[] jpegBytes = createTestImageBytes("jpg");
        byte[] pngBytes = createTestImageBytes("png");

        PunchPhotoStorageService.StoredPhoto storedJpeg = storageService.store(
                new MockMultipartFile("photo", "selfie.jpg", "image/jpeg", jpegBytes)
        );
        PunchPhotoStorageService.StoredPhoto storedPng = storageService.store(
                new MockMultipartFile("photo", "selfie.png", "image/png", pngBytes)
        );

        assertThat(storedJpeg.photoContentType()).isEqualTo("image/jpeg");
        assertThat(storedJpeg.photoStorageKey()).endsWith(".jpg");
        assertThat(storageService.read(storedJpeg.photoStorageKey())).isEqualTo(jpegBytes);

        assertThat(storedPng.photoContentType()).isEqualTo("image/png");
        assertThat(storedPng.photoStorageKey()).endsWith(".png");
        assertThat(storageService.read(storedPng.photoStorageKey())).isEqualTo(pngBytes);
    }

    @Test
    void shouldRejectNullAndEmptyUploads() {
        MockMultipartFile emptyFile = new MockMultipartFile(
                "photo",
                "empty.png",
                "image/png",
                new byte[0]
        );

        assertThatThrownBy(() -> storageService.store(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storageService.store(emptyFile))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectUnsupportedMimeTypes() throws IOException {
        byte[] pngBytes = createTestImageBytes("png");
        List<String> unsupportedTypes = List.of(
                "image/gif",
                "image/svg+xml",
                "text/plain",
                "application/octet-stream",
                ""
        );

        for (String mimeType : unsupportedTypes) {
            MockMultipartFile upload = new MockMultipartFile("photo", "punch.bin", mimeType, pngBytes);
            assertThatThrownBy(() -> storageService.store(upload))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        MockMultipartFile nullContentTypeUpload = new MockMultipartFile("photo", "punch.png", null, pngBytes);
        assertThatThrownBy(() -> storageService.store(nullContentTypeUpload))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectMimeTypeAndImageSignatureMismatch() throws IOException {
        byte[] pngBytes = createTestImageBytes("png");
        byte[] jpegBytes = createTestImageBytes("jpg");

        MockMultipartFile pngAsJpeg = new MockMultipartFile("photo", "spoof.jpg", "image/jpeg", pngBytes);
        MockMultipartFile jpegAsPng = new MockMultipartFile("photo", "spoof.png", "image/png", jpegBytes);

        assertThatThrownBy(() -> storageService.store(pngAsJpeg))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storageService.store(jpegAsPng))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectInvalidOrCorruptedImageBytes() {
        byte[] plainText = "not-a-valid-image".getBytes(StandardCharsets.UTF_8);
        byte[] truncatedPngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01};

        MockMultipartFile textUpload = new MockMultipartFile("photo", "bad.png", "image/png", plainText);
        MockMultipartFile corruptPngUpload = new MockMultipartFile("photo", "corrupt.png", "image/png", truncatedPngHeader);

        assertThatThrownBy(() -> storageService.store(textUpload))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storageService.store(corruptPngUpload))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectUploadExceedingFiveMegabytes() {
        byte[] oversized = new byte[(int) PunchPhotoStorageService.MAX_PHOTO_BYTES + 1];
        oversized[0] = (byte) 0x89;
        oversized[1] = 0x50;
        oversized[2] = 0x4E;
        oversized[3] = 0x47;
        oversized[4] = 0x0D;
        oversized[5] = 0x0A;
        oversized[6] = 0x1A;
        oversized[7] = 0x0A;

        MockMultipartFile upload = new MockMultipartFile("photo", "oversized.png", "image/png", oversized);

        assertThatThrownBy(() -> storageService.store(upload))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldThrowResourceNotFoundWhenReadingMissingPhoto() {
        String missingKey = UUID.randomUUID() + ".png";

        assertThatThrownBy(() -> storageService.read(missingKey))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldRejectInvalidTraversalAndMalformedStorageKeys() {
        String validKey = UUID.randomUUID() + ".png";
        List<String> malformedKeys = List.of(
                "",
                "   ",
                "../" + validKey,
                "..\\" + validKey,
                "/" + validKey,
                "subdir/" + validKey,
                "not-a-uuid.png",
                validKey.toUpperCase(Locale.ROOT),
                UUID.randomUUID() + ".gif",
                UUID.randomUUID().toString()
        );

        assertThatThrownBy(() -> storageService.read(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storageService.delete(null))
                .isInstanceOf(IllegalArgumentException.class);

        for (String key : malformedKeys) {
            assertThatThrownBy(() -> storageService.read(key))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> storageService.delete(key))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void shouldRejectEmptyStoredFileOnRead() throws IOException {
        String key = UUID.randomUUID() + ".png";
        Files.write(storageTempDir.resolve(key), new byte[0]);

        assertThatThrownBy(() -> storageService.read(key))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldRejectOversizedStoredFileOnRead() throws IOException {
        String key = UUID.randomUUID() + ".png";
        byte[] oversized = new byte[(int) PunchPhotoStorageService.MAX_PHOTO_BYTES + 1];
        Files.write(storageTempDir.resolve(key), oversized);

        assertThatThrownBy(() -> storageService.read(key))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldRejectDirectoryWithValidStorageKeyName() throws IOException {
        String key = UUID.randomUUID() + ".png";
        Path directoryTarget = storageTempDir.resolve(key);
        Files.createDirectory(directoryTarget);

        assertThatThrownBy(() -> storageService.read(key))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storageService.delete(key))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Files.isDirectory(directoryTarget)).isTrue();
    }

    @Test
    void shouldRejectSymbolicLinkTargetWhenOsPermitsSymlinks(@TempDir Path externalTempDir) throws IOException {
        Path externalTarget = externalTempDir.resolve("external-photo.png");
        Files.write(externalTarget, createTestImageBytes("png"));

        String linkKey = UUID.randomUUID() + ".png";
        Path symlinkPath = storageTempDir.resolve(linkKey);

        boolean symlinkCreated;
        try {
            Files.createSymbolicLink(symlinkPath, externalTarget);
            symlinkCreated = Files.isSymbolicLink(symlinkPath);
        } catch (UnsupportedOperationException | IOException | SecurityException ex) {
            symlinkCreated = false;
        }
        Assumptions.assumeTrue(symlinkCreated, "OS/user privileges do not allow creating symbolic links.");

        assertThatThrownBy(() -> storageService.read(linkKey))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storageService.delete(linkKey))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Files.exists(externalTarget)).isTrue();
    }

    @Test
    void shouldDeleteExistingStoredPhoto() throws IOException {
        PunchPhotoStorageService.StoredPhoto stored = storageService.store(
                new MockMultipartFile("photo", "punch.png", "image/png", createTestImageBytes("png"))
        );
        Path storedPath = storageTempDir.resolve(stored.photoStorageKey());
        assertThat(Files.exists(storedPath)).isTrue();

        storageService.delete(stored.photoStorageKey());

        assertThat(Files.exists(storedPath)).isFalse();
        assertThatThrownBy(() -> storageService.read(stored.photoStorageKey()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldBehaveSafelyWhenDeletingMissingPhoto() {
        String missingKey = UUID.randomUUID() + ".png";

        assertDoesNotThrow(() -> storageService.delete(missingKey));
    }

    @Test
    void shouldNotAffectUnrelatedFilesWhenDeletingPhoto() throws IOException {
        byte[] firstBytes = createTestImageBytes("png");
        byte[] secondBytes = createTestImageBytes("jpg");

        PunchPhotoStorageService.StoredPhoto firstPhoto = storageService.store(
                new MockMultipartFile("photo", "first.png", "image/png", firstBytes)
        );
        PunchPhotoStorageService.StoredPhoto secondPhoto = storageService.store(
                new MockMultipartFile("photo", "second.jpg", "image/jpeg", secondBytes)
        );

        Path unrelatedFile = storageTempDir.resolve("unrelated.txt");
        byte[] unrelatedBytes = "keep-intact".getBytes(StandardCharsets.UTF_8);
        Files.write(unrelatedFile, unrelatedBytes);

        storageService.delete(firstPhoto.photoStorageKey());

        assertThat(Files.exists(storageTempDir.resolve(firstPhoto.photoStorageKey()))).isFalse();
        assertThat(Files.readAllBytes(unrelatedFile)).isEqualTo(unrelatedBytes);
        assertThat(storageService.read(secondPhoto.photoStorageKey())).isEqualTo(secondBytes);
    }

    private static byte[] createTestImageBytes(String formatName) throws IOException {
        BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.BLUE);
            graphics.fillRect(0, 0, 8, 8);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        boolean written = ImageIO.write(image, formatName, out);
        assertThat(written).isTrue();
        return out.toByteArray();
    }
}
