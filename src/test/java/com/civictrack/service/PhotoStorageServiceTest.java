package com.civictrack.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PhotoStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void storesAndLoadsValidPngAndJpeg() {
        PhotoStorageService storage = new PhotoStorageService(tempDir.toString());

        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
        String pngPath = storage.store("photo.png", "image/png", png);
        assertTrue(pngPath.endsWith(".png"));

        var loaded = storage.load(pngPath).orElseThrow();
        assertEquals("image/png", loaded.contentType());
        assertArrayEquals(png, loaded.data());

        byte[] jpg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16};
        String jpgPath = storage.store("../../weird/path.jpg", "image/jpeg", jpg);
        assertFalse(jpgPath.contains(".."));
        assertTrue(jpgPath.endsWith(".jpg"));
    }

    @Test
    void rejectsEmptyOversizedSpoofedAndTraversalInputs() {
        PhotoStorageService storage = new PhotoStorageService(tempDir.toString());

        assertThrows(ComplaintServiceException.class, () -> storage.store("a.png", "image/png", new byte[0]));

        byte[] tooBig = new byte[PhotoStorageService.MAX_PHOTO_BYTES + 1];
        tooBig[0] = (byte) 0x89;
        tooBig[1] = 0x50;
        assertThrows(ComplaintServiceException.class, () -> storage.store("big.png", "image/png", tooBig));

        byte[] fakePng = "not-really-an-image".getBytes();
        assertThrows(ComplaintServiceException.class, () -> storage.store("evil.png", "image/png", fakePng));
        assertThrows(ComplaintServiceException.class, () -> storage.store("script.exe", "application/octet-stream", fakePng));

        assertTrue(storage.load("../secret.txt").isEmpty());
        assertTrue(storage.load("sub/file.png").isEmpty());
    }
}
