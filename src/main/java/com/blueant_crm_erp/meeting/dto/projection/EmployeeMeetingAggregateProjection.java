package com.blueant_crm_erp.meeting.dto.projection;

/**
 * Aggregated per-employee Prospect Meeting counts returned by a single grouped query.
 */
public record EmployeeMeetingAggregateProjection(
        Long employeeId,
        Long totalMeetings,
        Long scheduledMeetings,
        Long completedMeetings,
        Long rescheduledMeetings,
        Long cancelledMeetings,
        Long noShowMeetings,
        Long notConductedMeetings,
        Long pendingVerificationMeetings,
        Long verifiedMeetings,
        Long rejectedMeetings,
        Long clarificationMeetings
) {
}
