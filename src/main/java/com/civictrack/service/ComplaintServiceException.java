package com.civictrack.service;

/** A business-rule violation from the complaint service layer that is safe to display to the user. */
public class ComplaintServiceException extends RuntimeException {
    public ComplaintServiceException(String message) {
        super(message);
    }
}
