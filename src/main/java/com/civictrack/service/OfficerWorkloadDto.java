package com.civictrack.service;

/** Summary of an active field officer's current and completed complaint workload. */
public record OfficerWorkloadDto(Long officerId, String fullName, String email,
                                 long activeCount, long resolvedCount) {
}
