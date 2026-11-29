package com.civictrack.views.components;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.textfield.TextArea;

import java.util.function.Consumer;

/** Shared modal dialogs for complaint workflow actions: assign, review, reject, resolve, close, reopen. */
public final class ComplaintWorkflowDialogs {

    private ComplaintWorkflowDialogs() {
    }

    public static void openNoteDialog(String title,
                                      String helperParagraph,
                                      String fieldLabel,
                                      boolean required,
                                      String requiredMessage,
                                      String confirmText,
                                      ButtonVariant confirmVariant,
                                      Consumer<String> onConfirm) {
        Dialog d = new Dialog();
        d.setHeaderTitle(title);

        TextArea input = new TextArea(fieldLabel);
        input.setRequiredIndicatorVisible(required);
        input.setMaxLength(500);
        input.setHelperText("Maximum 500 characters");
        input.setWidth("420px");
        input.setMaxWidth("90vw");

        d.add(new Paragraph(helperParagraph), input);

        Button submit = new Button(confirmText, e -> {
            String value = input.getValue() == null ? "" : input.getValue().trim();
            if (required && value.isBlank()) {
                input.setInvalid(true);
                input.setErrorMessage(requiredMessage);
                return;
            }
            if (value.length() > 500) {
                input.setInvalid(true);
                input.setErrorMessage("Text must be 500 characters or fewer.");
                return;
            }
            input.setInvalid(false);
            onConfirm.accept(value);
            d.close();
        });
        submit.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        if (confirmVariant != null) {
            submit.addThemeVariants(confirmVariant);
        }

        d.getFooter().add(new Button("Cancel", e -> d.close()), submit);
        d.open();
    }
}
