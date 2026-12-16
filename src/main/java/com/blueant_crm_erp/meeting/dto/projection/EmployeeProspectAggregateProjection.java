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
        long pendingTask,
        long todaysTask,
        long future7DaysTask,
        long cum1Plus,
        long cum2Plus,
        long cum3Plus,
        long cum4Plus,
        long cum5Plus,
        long cum6Plus,
        long cum7Plus,
        long cum8Plus,
        long cum9Plus,
        long cum10Plus
) {
}
