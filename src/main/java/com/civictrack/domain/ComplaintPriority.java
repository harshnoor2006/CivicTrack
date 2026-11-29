package com.civictrack.domain;

/** Priority levels for civic complaints, each paired with a target resolution SLA in hours. */
public enum ComplaintPriority {
    LOW("Low", 168),
    MEDIUM("Medium", 120),
    HIGH("High", 48),
    URGENT("Urgent", 24);

    private final String label;
    private final long slaHours;

    ComplaintPriority(String label, long slaHours) {
        this.label = label;
        this.slaHours = slaHours;
    }

    public String getLabel() {
        return label;
    }

    public long getSlaHours() {
        return slaHours;
    }

    /** Suggests a sensible default priority based on civic category. */
    public static ComplaintPriority defaultFor(ComplaintCategory category) {
        if (category == null) {
            return MEDIUM;
        }
        return switch (category) {
            case PUBLIC_SAFETY -> URGENT;
            case WATER_SUPPLY, ELECTRICITY, DRAINAGE -> HIGH;
            case ROADS, STREETLIGHTS, SANITATION -> MEDIUM;
            case OTHER -> LOW;
        };
    }
}
