package com.blueant_crm_erp.meeting.dto.projection;

/**
 * Grouped per-employee prospect counts (eligible prospects, Pending/Overdue,
 * Last 30 Days contact buckets, and 4+ completed meetings).
 */
public record EmployeeProspectAggregateProjection(
        Long employeeId,
        long totalLeads,
        long pendingLeads,
        long overdueLeads,
        long notMetLast30Days,
        long onceMetLast30Days,
        long twiceOrMoreMetLast30Days,
        long prospectsWithFourPlusMeetings,
        long pendingTask
) {
}
