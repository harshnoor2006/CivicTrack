package com.civictrack.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores and retrieves complaint evidence photos on local disk with strict type, size, and path validation.
 */
@Service
public class PhotoStorageService {

    public static final int MAX_PHOTO_BYTES = 5 * 1024 * 1024; // 5 MB

    private final Path rootDir;

    public PhotoStorageService(@Value("${civictrack.upload-dir:uploads}") String uploadDir) {
        this.rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    /**
     * Validates image bytes and content type (via magic bytes) and writes the file with a safe UUID name.
     *
     * @return the relative filename to store in {@code complaints.photo_path}
     */
    public String store(String fileName, String contentType, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new ComplaintServiceException("Uploaded photo is empty.");
        }
        if (bytes.length > MAX_PHOTO_BYTES) {
            throw new ComplaintServiceException("Photo must be 5 MB or smaller.");
        }
        String ext = detectAllowedExtension(fileName, contentType, bytes);
        try {
            Files.createDirectories(rootDir);
            String storedName = UUID.randomUUID() + ext;
            Path target = resolveSafe(storedName);
            Files.write(target, bytes);
            return storedName;
        } catch (IOException ex) {
            throw new ComplaintServiceException("Could not save the uploaded photo. Please try again.");
        }
    }

    /**
     * Reads a previously stored photo if the path is valid and the file exists.
     */
    public Optional<StoredPhoto> load(String storedPath) {
        if (storedPath == null || storedPath.isBlank()) {
            return Optional.empty();
        }
        try {
            Path target = resolveSafe(storedPath.trim());
            if (!Files.isRegularFile(target)) {
                return Optional.empty();
            }
            byte[] data = Files.readAllBytes(target);
            return Optional.of(new StoredPhoto(target.getFileName().toString(), mimeTypeForName(storedPath), data));
        } catch (IllegalArgumentException | IOException ex) {
            return Optional.empty();
        }
    }

    /** Deletes a stored photo if it exists; ignores missing files. */
    public void deleteQuietly(String storedPath) {
        if (storedPath == null || storedPath.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(resolveSafe(storedPath.trim()));
        } catch (IllegalArgumentException | IOException ignored) {
        }
    }

    private Path resolveSafe(String relativeName) {
        if (relativeName.contains("/") || relativeName.contains("\\") || relativeName.contains("..")) {
            throw new IllegalArgumentException("Invalid photo path.");
        }
        Path resolved = rootDir.resolve(relativeName).normalize();
        if (!resolved.startsWith(rootDir) || resolved.equals(rootDir)) {
            throw new IllegalArgumentException("Photo path escapes upload directory.");
        }
        return resolved;
    }

    private String detectAllowedExtension(String fileName, String contentType, byte[] bytes) {
        if (isJpeg(bytes)) {
            return ".jpg";
        }
        if (isPng(bytes)) {
            return ".png";
        }
        if (isWebp(bytes)) {
            return ".webp";
        }
        String lowerType = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        String lowerName = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        if (lowerType.contains("jpeg") || lowerType.contains("jpg")
                || lowerType.contains("png") || lowerType.contains("webp")
                || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")
                || lowerName.endsWith(".png") || lowerName.endsWith(".webp")) {
            throw new ComplaintServiceException("The uploaded file does not appear to be a valid JPG, PNG, or WebP image.");
        }
        throw new ComplaintServiceException("Only JPG, PNG, and WebP image files are allowed.");
    }

    private boolean isJpeg(byte[] b) {
        return b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private boolean isPng(byte[] b) {
        return b.length >= 8
                && (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A;
    }

    private boolean isWebp(byte[] b) {
        return b.length >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private String mimeTypeForName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    public record StoredPhoto(String fileName, String contentType, byte[] data) {
    }
}
