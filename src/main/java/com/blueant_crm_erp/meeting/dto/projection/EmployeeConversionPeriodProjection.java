package com.blueant_crm_erp.meeting.dto.projection;

/**
 * Grouped per-employee Clients Made (Lead -> CONVERTED) counts across calendar windows
 * (thisWeek, thisMonth, lastMonth, and 4 chronological trend months).
 */
public record EmployeeConversionPeriodProjection(
        Long employeeId,
        long thisWeek,
        long thisMonth,
        long lastMonth,
        long month0,
        long month1,
        long month2,
        long month3
) {
}
