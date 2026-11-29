package com.civictrack.service;

import com.civictrack.domain.ComplaintCategory;

import java.util.Map;

/** Immutable snapshot of complaint counts returned to the admin dashboard. */
public record DashboardStatsDto(long total, long reported, long underReview,
                                long inProgress, long resolved, long reopened,
                                long overdue, Map<ComplaintCategory, Long> byCategory) {

    public DashboardStatsDto(long total, long reported, long underReview,
                             long inProgress, long resolved, long reopened,
                             Map<ComplaintCategory, Long> byCategory) {
        this(total, reported, underReview, inProgress, resolved, reopened, 0L, byCategory);
    }
}
