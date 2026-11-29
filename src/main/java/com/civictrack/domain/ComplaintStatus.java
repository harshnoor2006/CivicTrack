package com.civictrack.domain;

public enum ComplaintStatus {
    REPORTED("Reported"),
    UNDER_REVIEW("Under review"),
    ASSIGNED("Assigned"),
    IN_PROGRESS("In progress"),
    RESOLVED("Resolved"),
    CLOSED("Closed"),
    REOPENED("Reopened"),
    REJECTED("Rejected");

    private final String label;

    ComplaintStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** The single source of truth for the complaint workflow. */
    public boolean canTransitionTo(ComplaintStatus next) {
        return switch (this) {
            case REPORTED -> next == UNDER_REVIEW || next == REJECTED;
            case UNDER_REVIEW -> next == ASSIGNED || next == REJECTED;
            case ASSIGNED -> next == IN_PROGRESS;
            case IN_PROGRESS -> next == RESOLVED;
            case RESOLVED -> next == CLOSED || next == REOPENED;
            case REOPENED -> next == ASSIGNED;
            case CLOSED, REJECTED -> false;
        };
    }
}
