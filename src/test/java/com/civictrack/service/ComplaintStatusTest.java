package com.civictrack.service;

import com.civictrack.domain.ComplaintStatus;
import org.junit.jupiter.api.Test;

import static com.civictrack.domain.ComplaintStatus.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComplaintStatusTest {

    @Test
    void allowsTheImplementedWorkflow() {
        assertTrue(REPORTED.canTransitionTo(UNDER_REVIEW));
        assertTrue(REPORTED.canTransitionTo(REJECTED));
        assertTrue(UNDER_REVIEW.canTransitionTo(REJECTED));
        assertTrue(UNDER_REVIEW.canTransitionTo(ASSIGNED));
        assertTrue(ASSIGNED.canTransitionTo(IN_PROGRESS));
        assertTrue(IN_PROGRESS.canTransitionTo(RESOLVED));
        assertTrue(RESOLVED.canTransitionTo(CLOSED));
        assertTrue(RESOLVED.canTransitionTo(REOPENED));
        assertTrue(REOPENED.canTransitionTo(ASSIGNED));
    }

    @Test
    void blocksShortcutsAndTerminalStates() {
        assertFalse(REPORTED.canTransitionTo(ASSIGNED));
        assertFalse(REPORTED.canTransitionTo(CLOSED));
        assertFalse(UNDER_REVIEW.canTransitionTo(RESOLVED));
        assertFalse(ASSIGNED.canTransitionTo(RESOLVED));
        assertFalse(RESOLVED.canTransitionTo(ASSIGNED));
        assertFalse(REOPENED.canTransitionTo(RESOLVED));
        assertFalse(REOPENED.canTransitionTo(CLOSED));
        assertFalse(REOPENED.canTransitionTo(REJECTED));
        for (ComplaintStatus next : ComplaintStatus.values()) {
            assertFalse(REJECTED.canTransitionTo(next));
            assertFalse(CLOSED.canTransitionTo(next));
        }
    }
}
