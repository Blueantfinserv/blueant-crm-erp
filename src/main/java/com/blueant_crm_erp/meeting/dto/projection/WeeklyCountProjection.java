package com.blueant_crm_erp.meeting.dto.projection;

import java.time.LocalDate;

/**
 * Grouped weekly bucket count projection anchored on IST calendar week start date.
 */
public record WeeklyCountProjection(
        LocalDate weekStart,
        long count
) {
}
