package com.blueant_crm_erp.meeting.dto.request;

import com.blueant_crm_erp.meeting.enums.MeetingMode;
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
 * Filter request for Sales TL / Hierarchy Prospect drill-downs
 * (All Eligible, Pending, Overdue, Last 30 Days status, and 4+ Completed Meetings).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProspectDashboardDrilldownRequest {

    public enum ProspectBucket {
        ALL,
        PENDING,
        OVERDUE,
        NOT_MET_30D,
        ONCE_MET_30D,
        TWICE_OR_MORE_MET_30D,
        FOUR_PLUS_MEETINGS,
        TODAYS_TASK,
        FUTURE_7_DAYS,
        MIN_COMPLETED_MEETINGS
    }

    /**
     * Optional cumulative threshold (1..10) applied when bucket = MIN_COMPLETED_MEETINGS.
     */
    @Min(value = 1, message = "Minimum completed meetings threshold must be at least 1.")
    @Max(value = 10, message = "Minimum completed meetings threshold cannot exceed 10.")
    private Integer minCompletedMeetings;

    @Size(max = 100, message = "Search keyword cannot exceed 100 characters.")
    private String keyword;

    @Builder.Default
    private ProspectBucket bucket = ProspectBucket.ALL;

    /**
     * Optional date range applied specifically when bucket = FOUR_PLUS_MEETINGS.
     * When omitted, 4+ completed meetings uses lifetime count.
     */
    private LocalDate fromDate;
    private LocalDate toDate;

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

    /**
     * Defaults to true for TL/Head team drill-down parity (SM-only scope).
     * Set false to include caller's own assigned prospects.
     */
    @Builder.Default
    private Boolean smOnly = Boolean.TRUE;
}
