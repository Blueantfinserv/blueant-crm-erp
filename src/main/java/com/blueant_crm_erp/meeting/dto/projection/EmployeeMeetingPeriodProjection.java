package com.blueant_crm_erp.meeting.dto.projection;

/**
 * Grouped per-employee completed/conducted meeting counts across calendar windows
 * (today, thisWeek, thisMonth, lastMonth, and 4 chronological trend months).
 */
public record EmployeeMeetingPeriodProjection(
        Long employeeId,
        long today,
        long thisWeek,
        long thisMonth,
        long lastMonth,
        long month0,
        long month1,
        long month2,
        long month3
) {
}
