 package eams.backend.attendance.service;

import eams.backend.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Iterator;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Validates and persists employee attendance punch photos inside a canonical server-side
 * directory outside static web roots, using symbolic-link rejection, magic-byte checks,
 * ImageIO decoding for JPEG/PNG, RIFF/VP8 structural checks for WEBP, and UUID storage keys.
 */
@Service
public class PunchPhotoStorageService {

    public static final long MAX_PHOTO_BYTES = 5L * 1024L * 1024L;

    private static final int IO_BUFFER_SIZE = 8192;
    private static final int MAX_IMAGE_DIMENSION = 16_384;
    private static final long MAX_IMAGE_PIXELS = 100_000_000L;
    private static final int WEBP_MIN_BYTES = 20;
    private static final int WEBP_VP8X_PAYLOAD_BYTES = 10;
    private static final Pattern STORAGE_KEY_PATTERN = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)$"
    );

    private final Path storageRoot;

    public PunchPhotoStorageService(
            @Value("${attendance.photo.storage-dir:./data/attendance-photos}") String storageDir) {
        if (storageDir == null || storageDir.isBlank()) {
            throw new IllegalStateException("Attendance photo storage directory must not be blank.");
        }
        this.storageRoot = initializeCanonicalStorageRoot(Path.of(storageDir.trim()));
    }

    /**
     * Validates an uploaded photo's size, declared content type, magic-byte signature, and
     * image structure/decodability, then writes the original bytes under a server-generated
     * UUID storage key without overwriting existing files.
     */
    public StoredPhoto store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Photo file is required.");
        }

        ImageFormat declaredFormat = parseDeclaredFormat(file.getContentType());
        byte[] photoBytes = readBoundedBytes(file);
        ImageFormat detectedFormat = detectFormat(photoBytes);

        if (detectedFormat == null) {
            throw new IllegalArgumentException("Unsupported or malformed image file signature.");
        }
        if (detectedFormat != declaredFormat) {
            throw new IllegalArgumentException("Photo file content does not match declared content type.");
        }

        validateImageContent(photoBytes, detectedFormat);

        String storageKey = UUID.randomUUID() + "." + detectedFormat.extension();
        ensureStorageRootSafe();
        Path targetPath = resolveWithinRoot(storageKey);

        try {
            writeNewFile(targetPath, photoBytes);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store attendance punch photo.", ex);
        }

        return new StoredPhoto(storageKey, detectedFormat.contentType());
    }

    /**
     * Reads and returns the raw bytes of a previously stored photo identified strictly by its
     * server-generated UUID storage key, rejecting symlinks, non-regular files, empty files,
     * and files exceeding {@link #MAX_PHOTO_BYTES}.
     */
    public byte[] read(String photoStorageKey) {
        Path targetPath = resolveWithinRoot(photoStorageKey);
        if (!Files.exists(targetPath, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResourceNotFoundException("Attendance punch photo not found");
        }
        if (Files.isSymbolicLink(targetPath) || !Files.isRegularFile(targetPath, LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalArgumentException("Invalid photo storage key.");
        }

        try (FileChannel channel = FileChannel.open(targetPath, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            long initialSize = channel.size();
            if (initialSize > MAX_PHOTO_BYTES) {
                throw new IllegalStateException("Stored attendance punch photo exceeds maximum allowed size.");
            }

            ByteArrayOutputStream buffer = new ByteArrayOutputStream(
                    (int) Math.min(Math.max(initialSize, 0L), MAX_PHOTO_BYTES)
            );
            ByteBuffer chunk = ByteBuffer.allocate(IO_BUFFER_SIZE);
            long totalRead = 0L;
            while (channel.read(chunk) != -1) {
                chunk.flip();
                int bytesRead = chunk.remaining();
                if (bytesRead > 0) {
                    totalRead += bytesRead;
                    if (totalRead > MAX_PHOTO_BYTES) {
                        throw new IllegalStateException("Stored attendance punch photo exceeds maximum allowed size.");
                    }
                    buffer.write(chunk.array(), 0, bytesRead);
                }
                chunk.clear();
            }

            byte[] photoBytes = buffer.toByteArray();
            if (photoBytes.length == 0) {
                throw new IllegalStateException("Stored attendance punch photo is empty.");
            }
            return photoBytes;
        } catch (NoSuchFileException ex) {
            throw new ResourceNotFoundException("Attendance punch photo not found");
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read attendance punch photo.", ex);
        }
    }

    /**
     * Deletes a previously stored photo identified strictly by its server-generated storage key.
     */
    public void delete(String photoStorageKey) {
        Path targetPath = resolveWithinRoot(photoStorageKey);
        try {
            if (Files.isSymbolicLink(targetPath) || Files.isDirectory(targetPath, LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalArgumentException("Invalid photo storage key.");
            }
            Files.deleteIfExists(targetPath);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to delete attendance punch photo.", ex);
        }
    }

    private static Path initializeCanonicalStorageRoot(Path configuredPath) {
        Path normalized = configuredPath.toAbsolutePath().normalize();
        if (Files.isSymbolicLink(normalized)) {
            throw new IllegalStateException("Attendance photo storage directory must not be a symbolic link.");
        }
        if (Files.exists(normalized, LinkOption.NOFOLLOW_LINKS)
                && !Files.isDirectory(normalized, LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalStateException("Attendance photo storage path must be a directory.");
        }
        try {
            Files.createDirectories(normalized);
            if (Files.isSymbolicLink(normalized) || !Files.isDirectory(normalized, LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalStateException("Attendance photo storage directory must not be a symbolic link.");
            }
            Path canonicalRoot = normalized.toRealPath();
            if (Files.isSymbolicLink(canonicalRoot) || !Files.isDirectory(canonicalRoot, LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalStateException("Canonical attendance photo storage root is invalid.");
            }
            return canonicalRoot;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to initialize attendance photo storage directory.", ex);
        }
    }

    private void ensureStorageRootSafe() {
        if (Files.isSymbolicLink(storageRoot)) {
            throw new IllegalStateException("Attendance photo storage root must not be a symbolic link.");
        }
        try {
            Files.createDirectories(storageRoot);
            if (Files.isSymbolicLink(storageRoot) || !Files.isDirectory(storageRoot, LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalStateException("Attendance photo storage root is invalid.");
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to prepare attendance photo storage directory.", ex);
        }
    }

    private Path resolveWithinRoot(String photoStorageKey) {
        if (photoStorageKey == null || photoStorageKey.isBlank()
                || !STORAGE_KEY_PATTERN.matcher(photoStorageKey).matches()) {
            throw new IllegalArgumentException("Invalid photo storage key.");
        }
        if (Files.isSymbolicLink(storageRoot)) {
            throw new IllegalStateException("Attendance photo storage root must not be a symbolic link.");
        }

        Path resolved = storageRoot.resolve(photoStorageKey).normalize();
        if (!resolved.startsWith(storageRoot) || !storageRoot.equals(resolved.getParent())) {
            throw new IllegalArgumentException("Resolved photo path is outside storage root.");
        }
        return resolved;
    }

    private static void validateImageContent(byte[] photoBytes, ImageFormat format) {
        switch (format) {
            case JPEG, PNG -> validateDecodableWithImageIo(photoBytes, format);
            case WEBP -> validateWebpStructure(photoBytes);
        }
    }

    private static void validateDecodableWithImageIo(byte[] photoBytes, ImageFormat expectedFormat) {
        try (ImageInputStream inputStream = ImageIO.createImageInputStream(new ByteArrayInputStream(photoBytes))) {
            if (inputStream == null) {
                throw new IllegalArgumentException("Malformed or undecodable image file.");
            }

            Iterator<ImageReader> readers = ImageIO.getImageReaders(inputStream);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("Malformed or undecodable image file.");
            }

            ImageReader reader = readers.next();
            try {
                String readerFormat = reader.getFormatName();
                if (readerFormat == null
                        || !expectedFormat.imageIoFormatName().equalsIgnoreCase(readerFormat.trim())) {
                    throw new IllegalArgumentException("Photo file content does not match declared content type.");
                }

                reader.setInput(inputStream, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0
                        || width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION
                        || (long) width * height > MAX_IMAGE_PIXELS) {
                    throw new IllegalArgumentException("Photo dimensions are invalid or exceed supported limits.");
                }

                BufferedImage decoded = reader.read(0);
                if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
                    throw new IllegalArgumentException("Malformed or undecodable image file.");
                }
            } finally {
                reader.dispose();
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new IllegalArgumentException("Malformed or undecodable image file.", ex);
        }
    }

    private static void validateWebpStructure(byte[] bytes) {
        if (!isWebp(bytes) || bytes.length < WEBP_MIN_BYTES) {
            throw new IllegalArgumentException("Malformed WEBP image structure.");
        }

        long riffDeclaredSize = readUnsignedInt32LittleEndian(bytes, 4);
        if (riffDeclaredSize < 12L || 8L + riffDeclaredSize != bytes.length) {
            throw new IllegalArgumentException("Malformed WEBP RIFF container size.");
        }

        int offset = 12;
        boolean hasValidPrimaryChunk = false;
        boolean hasImageBitstreamChunk = false;

        while (offset < bytes.length) {
            if (offset + 8 > bytes.length) {
                throw new IllegalArgumentException("Truncated WEBP chunk header.");
            }

            String fourCc = readFourCc(bytes, offset);
            long chunkSize = readUnsignedInt32LittleEndian(bytes, offset + 4);
            long payloadEnd = offset + 8L + chunkSize;
            if (payloadEnd > bytes.length) {
                throw new IllegalArgumentException("Malformed WEBP chunk length.");
            }

            if (offset == 12) {
                if ("VP8 ".equals(fourCc) || "VP8L".equals(fourCc)) {
                    if (chunkSize == 0L) {
                        throw new IllegalArgumentException("Empty WEBP image chunk.");
                    }
                    hasValidPrimaryChunk = true;
                    hasImageBitstreamChunk = true;
                } else if ("VP8X".equals(fourCc)) {
                    if (chunkSize != WEBP_VP8X_PAYLOAD_BYTES) {
                        throw new IllegalArgumentException("Invalid WEBP VP8X chunk size.");
                    }
                    hasValidPrimaryChunk = true;
                } else {
                    throw new IllegalArgumentException("Invalid WEBP primary chunk identifier.");
                }
            } else if ("VP8 ".equals(fourCc) || "VP8L".equals(fourCc) || "ANMF".equals(fourCc)) {
                if (chunkSize == 0L) {
                    throw new IllegalArgumentException("Empty WEBP image chunk.");
                }
                hasImageBitstreamChunk = true;
            }

            long paddedEnd = payloadEnd + (chunkSize & 1L);
            if (paddedEnd > bytes.length) {
                throw new IllegalArgumentException("Malformed WEBP chunk padding.");
            }
            offset = (int) paddedEnd;
        }

        if (!hasValidPrimaryChunk || !hasImageBitstreamChunk) {
            throw new IllegalArgumentException("Missing valid WEBP image chunk.");
        }
    }

    private static long readUnsignedInt32LittleEndian(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFFL)
                | ((bytes[offset + 1] & 0xFFL) << 8)
                | ((bytes[offset + 2] & 0xFFL) << 16)
                | ((bytes[offset + 3] & 0xFFL) << 24);
    }

    private static String readFourCc(byte[] bytes, int offset) {
        return new String(new char[]{
                (char) (bytes[offset] & 0xFF),
                (char) (bytes[offset + 1] & 0xFF),
                (char) (bytes[offset + 2] & 0xFF),
                (char) (bytes[offset + 3] & 0xFF)
        });
    }

    private static void writeNewFile(Path targetPath, byte[] photoBytes) throws IOException {
        boolean createdByInvocation = false;
        try (FileChannel channel = FileChannel.open(
                targetPath,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS)) {
            createdByInvocation = true;
            ByteBuffer buffer = ByteBuffer.wrap(photoBytes);
            while (buffer.hasRemaining()) {
                if (channel.write(buffer) <= 0) {
                    throw new IOException("Failed to make progress writing photo bytes.");
                }
            }
            channel.force(true);
        } catch (IOException ex) {
            if (createdByInvocation) {
                try {
                    Files.deleteIfExists(targetPath);
                } catch (IOException ignored) {
                    // Best-effort cleanup of partially written file created by this invocation.
                }
            }
            throw ex;
        }
    }

    private static byte[] readBoundedBytes(MultipartFile file) {
        if (file.getSize() > MAX_PHOTO_BYTES) {
            throw new IllegalArgumentException("Photo size must not exceed 5 MB.");
        }
        try (InputStream in = file.getInputStream();
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[IO_BUFFER_SIZE];
            long totalRead = 0L;
            int bytesRead;
            while ((bytesRead = in.read(chunk)) != -1) {
                totalRead += bytesRead;
                if (totalRead > MAX_PHOTO_BYTES) {
                    throw new IllegalArgumentException("Photo size must not exceed 5 MB.");
                }
                buffer.write(chunk, 0, bytesRead);
            }
            byte[] bytes = buffer.toByteArray();
            if (bytes.length == 0) {
                throw new IllegalArgumentException("Photo file must not be empty.");
            }
            return bytes;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read uploaded photo.", ex);
        }
    }

    private static ImageFormat parseDeclaredFormat(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            throw new IllegalArgumentException("Photo content type is required.");
        }
        String normalized = contentType.trim().toLowerCase(Locale.ROOT);
        for (ImageFormat format : ImageFormat.values()) {
            if (format.contentType().equals(normalized)) {
                return format;
            }
        }
        throw new IllegalArgumentException("Unsupported photo content type. Allowed: image/jpeg, image/png, image/webp.");
    }

    private static ImageFormat detectFormat(byte[] bytes) {
        if (isJpeg(bytes)) {
            return ImageFormat.JPEG;
        }
        if (isPng(bytes)) {
            return ImageFormat.PNG;
        }
        if (isWebp(bytes)) {
            return ImageFormat.WEBP;
        }
        return null;
    }

    private static boolean isJpeg(byte[] bytes) {
        return bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF;
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A;
    }

    private static boolean isWebp(byte[] bytes) {
        return bytes.length >= 12
                && bytes[0] == 'R'
                && bytes[1] == 'I'
                && bytes[2] == 'F'
                && bytes[3] == 'F'
                && bytes[8] == 'W'
                && bytes[9] == 'E'
                && bytes[10] == 'B'
                && bytes[11] == 'P';
    }

    private enum ImageFormat {
        JPEG("image/jpeg", "jpg", "JPEG"),
        PNG("image/png", "png", "PNG"),
        WEBP("image/webp", "webp", null);

        private final String contentType;
        private final String extension;
        private final String imageIoFormatName;

        ImageFormat(String contentType, String extension, String imageIoFormatName) {
            this.contentType = contentType;
            this.extension = extension;
            this.imageIoFormatName = imageIoFormatName;
        }

        String contentType() {
            return contentType;
        }

        String extension() {
            return extension;
        }

        String imageIoFormatName() {
            return imageIoFormatName;
        }
    }

    /**
     * Immutable storage metadata returned after persisting a validated punch photo.
     */
    public record StoredPhoto(
            String photoStorageKey,
            String photoContentType
    ) {
    }
}
