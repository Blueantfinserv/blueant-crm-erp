package com.blueant_crm_erp.meeting.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TeamMeetingPerformanceResponse {

    private Long smTlId;
    private String smTlEmployeeCode;
    private String smTlName;
    private int memberCount;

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

    private List<MemberMeetingPerformanceResponse> members;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private MemberMeetingPerformanceResponse ownPerformance;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private RoleGroupPerformanceSummary rmTeamSummary;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private RoleGroupPerformanceSummary scTeamSummary;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private RoleGroupPerformanceSummary combinedTeamSummary;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<MemberMeetingPerformanceResponse> rmMembers;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<MemberMeetingPerformanceResponse> scMembers;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private ClientPortfolioMetrics rmTeamClientMetrics;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private ClientPortfolioMetrics scTeamClientMetrics;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private ClientPortfolioMetrics combinedTeamClientMetrics;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<ClientBusinessDetailItem> clientBusinessDetails;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long clientBusinessDetailsTotalCount;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Integer clientBusinessDetailsLimit;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Boolean clientBusinessDetailsTruncated;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoleGroupPerformanceSummary {
        private String roleCode;
        private int memberCount;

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
}
