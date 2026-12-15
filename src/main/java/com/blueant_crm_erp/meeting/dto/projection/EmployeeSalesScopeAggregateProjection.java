package com.blueant_crm_erp.meeting.dto.projection;

/**
 * Combined per-employee Sales Dashboard aggregate projection combining
 * eligible prospect counts (Pending/Overdue/30d/4+), completed meeting period counts,
 * and Clients Made conversion period counts in a single DB query.
 */
public record EmployeeSalesScopeAggregateProjection(
        Long employeeId,
        long totalLeads,
        long pendingLeads,
        long overdueLeads,
        long notMetLast30Days,
        long onceMetLast30Days,
        long twiceOrMoreMetLast30Days,
        long prospectsWithFourPlusMeetings,
        long meetingsToday,
        long meetingsThisWeek,
        long meetingsThisMonth,
        long meetingsLastMonth,
        long meetingsMonth0,
        long meetingsMonth1,
        long meetingsMonth2,
        long meetingsMonth3,
        long conversionsThisWeek,
        long conversionsThisMonth,
        long conversionsLastMonth,
        long conversionsMonth0,
        long conversionsMonth1,
        long conversionsMonth2,
        long conversionsMonth3,
        long pendingTask
) {
}
