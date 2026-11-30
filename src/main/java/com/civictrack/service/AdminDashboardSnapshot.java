package com.civictrack.service;

import com.civictrack.domain.Complaint;

import java.util.List;

/** Combined admin dashboard payload fetched under a single role check and transaction. */
public record AdminDashboardSnapshot(DashboardStatsDto stats,
                                     List<OfficerWorkloadDto> workloads,
                                     List<Complaint> recent) {
}
