package com.blueant_crm_erp.meeting.dto.request;

import com.blueant_crm_erp.meeting.enums.AnalyticsGranularity;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only request DTO for RM_TL Dashboard Analytics
 * ({@code POST /api/v1/meetings/dashboard/rm-tl/analytics}).
 *
 * <p>Supports both:
 * <ul>
 *   <li><b>Dynamic mode</b>: provide {@code fromDate}, {@code toDate}, and {@code granularity}
 *       ({@code DAILY}, {@code WEEKLY}, {@code MONTHLY}).</li>
 *   <li><b>Legacy mode</b> (backward compatible): omit dynamic fields and provide optional
 *       {@code year} / {@code anchorDate}.</li>
 * </ul>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RmTlAnalyticsRequest {

    @Schema(description = "Dynamic mode start date (inclusive, Asia/Kolkata). Required when any dynamic field is supplied.", example = "2026-01-01")
    private LocalDate fromDate;

    @Schema(description = "Dynamic mode end date (inclusive, Asia/Kolkata). Required when any dynamic field is supplied.", example = "2026-12-29")
    private LocalDate toDate;

    @Schema(description = "Dynamic reporting bucket granularity (DAILY, WEEKLY, MONTHLY). Required when any dynamic field is supplied.", example = "WEEKLY")
    private AnalyticsGranularity granularity;

    @Schema(description = "Legacy mode optional calendar year (Jan-Dec). Defaults to the year of anchorDate (IST today).", example = "2026")
    @Min(value = 2000, message = "Year must be between 2000 and 2100.")
    @Max(value = 2100, message = "Year must be between 2000 and 2100.")
    private Integer year;

    @Schema(description = "Legacy mode optional IST anchor date used for WTD/YTD/current-month cutoffs. Defaults to current IST date.", example = "2026-12-28")
    private LocalDate anchorDate;

    @Schema(description = "Optional single direct-report RM user ID to filter analytics to one RM.")
    private Long rmEmployeeId;

    @Size(max = 50, message = "RM employee IDs filter cannot exceed 50 items.")
    private List<Long> rmEmployeeIds;

    @Schema(description = "Optional single direct-report SC user ID to filter analytics to one SC.")
    private Long scEmployeeId;

    @Size(max = 50, message = "SC employee IDs filter cannot exceed 50 items.")
    private List<Long> scEmployeeIds;

    @Size(max = 10, message = "Meeting modes filter cannot exceed 10 items.")
    @Schema(description = "Optional meeting mode filter (defaults to PHYSICAL, ONLINE, PHONE).")
    private List<MeetingMode> meetingModes;
}
