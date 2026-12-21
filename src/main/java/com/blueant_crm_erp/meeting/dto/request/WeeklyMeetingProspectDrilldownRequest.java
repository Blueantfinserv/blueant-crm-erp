package com.blueant_crm_erp.meeting.dto.request;

import com.blueant_crm_erp.meeting.enums.MeetingMode;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

/**
 * Drill-down filter request for unique prospects met within a calendar week
 * matching Weekly Meeting Conducted Trend buckets.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeeklyMeetingProspectDrilldownRequest {

    /**
     * Week start date from WeeklyTrendPoint.weekStart. When omitted, defaults to
     * current IST week Monday (or fromDate/toDate when explicitly passed).
     */
    private LocalDate weekStart;

    private LocalDate fromDate;
    private LocalDate toDate;

    @Size(max = 100, message = "Search keyword cannot exceed 100 characters.")
    private String keyword;

    @Size(max = 10, message = "Meeting modes filter cannot exceed 10 items.")
    private List<MeetingMode> meetingModes;

    private Long smEmployeeId;

    @Size(max = 50, message = "SM employee IDs filter cannot exceed 50 items.")
    private List<Long> smEmployeeIds;

    private Long smTlEmployeeId;

    @Size(max = 50, message = "SM TL employee IDs filter cannot exceed 50 items.")
    private List<Long> smTlEmployeeIds;

    private Long rmEmployeeId;

    @Size(max = 50, message = "RM employee IDs filter cannot exceed 50 items.")
    private List<Long> rmEmployeeIds;

    private Long scEmployeeId;

    @Size(max = 50, message = "SC employee IDs filter cannot exceed 50 items.")
    private List<Long> scEmployeeIds;

    @Builder.Default
    private Boolean smOnly = Boolean.TRUE;
}
