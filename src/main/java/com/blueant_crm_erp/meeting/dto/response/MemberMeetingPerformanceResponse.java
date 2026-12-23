package com.blueant_crm_erp.meeting.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MemberMeetingPerformanceResponse {

    private Long employeeId;
    private String employeeCode;
    private String employeeName;
    private String roleCode;
    private Long reportingManagerId;

    private long totalMeetings;
    private long scheduledMeetings;
    private long completedMeetings;
    private long rescheduledMeetings;
    private long cancelledMeetings;
    private long noShowMeetings;
    private long notConductedMeetings;

    private long pendingVerificationMeetings;
    private long verifiedMeetings;
    private long rejectedMeetings;
    private long clarificationMeetings;

    private long totalLeads;
    private long pendingLeads;
    private long overdueLeads;
    private long pendingTask;
    private long todaysTask;
    private long future7DaysTask;
    private long completedMeetingsToday;
    private long completedMeetingsThisWeek;
    private long completedMeetingsThisMonth;
    private long completedMeetingsLastMonth;
    private long conversionsThisWeek;
    private long conversionsThisMonth;
    private long conversionsLastMonth;
    private long notMetLast30Days;
    private long onceMetLast30Days;
    private long twiceOrMoreMetLast30Days;
    private long prospectsWithFourPlusMeetings;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private ClientPortfolioMetrics clientMetrics;
}
