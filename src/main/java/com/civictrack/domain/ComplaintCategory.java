package com.civictrack.domain;

public enum ComplaintCategory {
    ROADS("Roads & potholes"),
    WATER_SUPPLY("Water supply"),
    SANITATION("Sanitation & garbage"),
    DRAINAGE("Drainage & sewage"),
    STREETLIGHTS("Street lights"),
    ELECTRICITY("Electricity"),
    PUBLIC_SAFETY("Public safety"),
    OTHER("Other");

    private final String label;

    ComplaintCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
