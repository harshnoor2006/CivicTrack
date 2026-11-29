package com.civictrack.views.components;

import com.civictrack.service.PhotoStorageService;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.UploadHandler;

/** Reusable single-image upload component with JPG/PNG/WebP validation and inline preview. */
public class PhotoUploadField extends VerticalLayout {

    private final Upload upload = new Upload();
    private final Div previewBox = new Div();
    private String pendingFileName;
    private String pendingContentType;
    private byte[] pendingBytes;

    public PhotoUploadField(String hintText) {
        setPadding(false);
        setSpacing(true);

        Paragraph hint = new Paragraph(hintText);
        hint.addClassName("timeline-meta");

        upload.setUploadHandler(UploadHandler.inMemory((metadata, data) -> {
            pendingFileName = metadata.fileName();
            pendingContentType = metadata.contentType();
            pendingBytes = data;
            showPreview(metadata.fileName(), metadata.contentType(), data);
        }));
        upload.setMaxFiles(1);
        upload.setMaxFileSize(PhotoStorageService.MAX_PHOTO_BYTES);
        upload.setAcceptedMimeTypes("image/jpeg", "image/png", "image/webp");
        upload.setAcceptedFileExtensions(".jpg", ".jpeg", ".png", ".webp");
        upload.setDropLabel(new Span("Drop a photo here or click Upload"));
        upload.addFileRejectedListener(e ->
                ViewHelper.error("Photo rejected: only JPG, PNG, or WebP images up to 5 MB are allowed."));
        upload.addFileRemovedListener(e -> clearPending());

        add(hint, upload, previewBox);
    }

    /** Stores the uploaded photo if one was selected, otherwise returns null. */
    public String storeIfPresent(PhotoStorageService storage) {
        if (pendingBytes == null || pendingBytes.length == 0) {
            return null;
        }
        return storage.store(pendingFileName, pendingContentType, pendingBytes);
    }

    public void clear() {
        upload.clearFileList();
        clearPending();
    }

    private void showPreview(String fileName, String contentType, byte[] data) {
        previewBox.removeAll();
        Image preview = ViewHelper.memoryImage(fileName, contentType, data, "Selected photo preview", "photo-preview");
        Span caption = new Span(fileName);
        caption.addClassName("timeline-meta");
        Button remove = new Button("Remove photo", e -> clear());
        remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_ERROR);

        HorizontalLayout controls = new HorizontalLayout(caption, remove);
        controls.setAlignItems(Alignment.CENTER);
        previewBox.add(preview, controls);
    }

    private void clearPending() {
        pendingFileName = null;
        pendingContentType = null;
        pendingBytes = null;
        previewBox.removeAll();
    }
}
