package com.civictrack.views.citizen;

import com.civictrack.domain.Complaint;
import com.civictrack.domain.ComplaintCategory;
import com.civictrack.domain.ComplaintPriority;
import com.civictrack.domain.UserRoles;
import com.civictrack.service.ComplaintService;
import com.civictrack.service.ComplaintServiceException;
import com.civictrack.service.PhotoStorageService;
import com.civictrack.views.components.PhotoUploadField;
import com.civictrack.views.components.ViewHelper;
import com.civictrack.views.shared.MainLayout;
import com.vaadin.flow.component.HasValidation;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.RolesAllowed;
import org.springframework.security.access.AccessDeniedException;

@Route(value = "submit", layout = MainLayout.class)
@PageTitle("Submit complaint | CivicTrack")
@RolesAllowed("ROLE_" + UserRoles.CITIZEN)
public class SubmitComplaintView extends VerticalLayout {

    private final ComplaintService service;
    private final PhotoStorageService photoStorage;

    private final TextField title = new TextField("Title");
    private final TextArea description = new TextArea("Description");
    private final ComboBox<ComplaintCategory> category = new ComboBox<>("Category");
    private final ComboBox<ComplaintPriority> priority = new ComboBox<>("Priority");
    private final TextField location = new TextField("Location");
    private final PhotoUploadField photoUpload =
            new PhotoUploadField("Optional photo evidence (JPG, PNG, or WebP, max 5 MB)");

    public SubmitComplaintView(ComplaintService service, PhotoStorageService photoStorage) {
        this.service = service;
        this.photoStorage = photoStorage;
        setMaxWidth("760px");

        Paragraph subtitle = new Paragraph("Provide clear details, priority, and an optional photo so officers can resolve it quickly.");
        subtitle.addClassName("page-subtitle");

        title.setMaxLength(150);
        title.setRequiredIndicatorVisible(true);
        title.setHelperText("Brief summary of the issue (max 150 characters)");

        description.setMinHeight("160px");
        description.setRequiredIndicatorVisible(true);
        description.setHelperText("Provide clear details so officers can inspect and resolve the issue");

        category.setItems(ComplaintCategory.values());
        category.setItemLabelGenerator(ComplaintCategory::getLabel);
        category.setRequiredIndicatorVisible(true);
        category.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                priority.setValue(ComplaintPriority.defaultFor(e.getValue()));
            }
        });

        priority.setItems(ComplaintPriority.values());
        priority.setItemLabelGenerator(p -> p.getLabel() + " (" + p.getSlaHours() + "h SLA)");
        priority.setValue(ComplaintPriority.MEDIUM);
        priority.setRequiredIndicatorVisible(true);
        priority.setHelperText("Auto-suggested from category; adjust if safety or urgency warrants");

        location.setPlaceholder("Street, landmark, area");
        location.setMaxLength(255);
        location.setRequiredIndicatorVisible(true);

        FormLayout form = new FormLayout(title, category, priority, location, description);
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));

        Button submit = new Button("Submit complaint", e -> submit());
        submit.addThemeVariants(ButtonVariant.LUMO_PRIMARY);

        Div card = new Div(subtitle, form, photoUpload, submit);
        card.addClassName("form-card");
        add(new H2("Report a civic issue"), card);
    }

    private void submit() {
        if (!validate()) {
            return;
        }
        String storedPhotoPath = null;
        try {
            storedPhotoPath = photoUpload.storeIfPresent(photoStorage);
            Complaint c = service.submitComplaint(title.getValue(), description.getValue(),
                    category.getValue(), location.getValue(), storedPhotoPath, priority.getValue());
            ViewHelper.success("Complaint submitted. Your tracking code is " + c.getComplaintCode());
            UI.getCurrent().navigate(MyComplaintsView.class);
        } catch (ComplaintServiceException | AccessDeniedException ex) {
            photoStorage.deleteQuietly(storedPhotoPath);
            ViewHelper.error(ex.getMessage());
        }
    }

    private boolean validate() {
        boolean ok = true;
        ok &= require(!title.isEmpty() && title.getValue().trim().length() <= 150,
                title, "Enter a title (1 to 150 characters).");
        ok &= require(!description.isEmpty(),
                description, "Please describe the issue in detail.");
        if (category.isEmpty()) {
            category.setInvalid(true);
            category.setErrorMessage("Please select a category.");
            ok = false;
        } else {
            category.setInvalid(false);
        }
        if (priority.isEmpty()) {
            priority.setInvalid(true);
            priority.setErrorMessage("Please select a priority.");
            ok = false;
        } else {
            priority.setInvalid(false);
        }
        ok &= require(!location.isEmpty() && location.getValue().trim().length() <= 255,
                location, "Enter the street, landmark, or area.");
        return ok;
    }

    private boolean require(boolean valid, HasValidation field, String message) {
        field.setInvalid(!valid);
        if (!valid) {
            field.setErrorMessage(message);
        }
        return valid;
    }
}
