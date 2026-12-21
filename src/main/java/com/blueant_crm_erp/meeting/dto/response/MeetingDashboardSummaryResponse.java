package com.blueant_crm_erp.meeting.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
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
public class MeetingDashboardSummaryResponse {

    private Long callerUserId;
    private String callerEmployeeCode;
    private String callerName;
    private String callerRoleCode;

    private int authorizedEmployeeCount;
    private int authorizedTeamCount;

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

    private OwnMeetingMetrics ownMetrics;

    /**
     * Sales TL / Hierarchy team aggregates computed strictly across eligible
     * direct-report / descendant SALES_MANAGER members (excluding caller TL/Head and RM/SC/PC).
     */
    @Schema(description = "Sales TL / Hierarchy team aggregates across eligible SALES_MANAGER members. "
            + "Scoped by hierarchy filters, keyword, meetingModes, and optional fromDate/toDate (for 4+ completed meetings); "
            + "ignores legacy status/verification/type filters on the summary request.")
    private SalesScopeDashboardMetrics teamMetrics;

    /**
     * Caller-only prospect, completed-meeting period, conversion, 30-day contact status,
     * and 4+ completed-meeting metrics, strictly separated from {@link #teamMetrics}.
     */
    @Schema(description = "Caller-only Sales Dashboard metrics strictly separated from teamMetrics.")
    private SalesScopeDashboardMetrics ownDashboardMetrics;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Combined metrics for direct reporting RELATIONSHIP_MANAGER members (RM_TL summary only).")
    private RoleHierarchyGroupSummary rmTeamMetrics;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Combined metrics for direct reporting SALES_COORDINATOR members (RM_TL summary only).")
    private RoleHierarchyGroupSummary scTeamMetrics;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Overall combined RM_TL hierarchy totals across RM_TL own + reporting RM + reporting SC without double counting (RM_TL summary only).")
    private RoleHierarchyGroupSummary overallHierarchyMetrics;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoleHierarchyGroupSummary {
        private String roleCode;
        private int memberCount;
        private OwnMeetingMetrics meetingMetrics;
        private SalesScopeDashboardMetrics dashboardMetrics;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OwnMeetingMetrics {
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
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SalesScopeDashboardMetrics {
        private int totalMembers;
        private long totalLeads;
        private long pendingLeads;
        private long overdueLeads;
        @Schema(description = "Non-overlapping count of eligible pending actionable leads without an active "
                + "scheduled FOLLOW_UP meeting plus eligible active scheduled/rescheduled FOLLOW_UP meeting tasks "
                + "whose parent prospect is eligible and not overdue.")
        private long pendingTask;
        @Schema(description = "Non-overlapping count of actionable tasks due today (IST): scheduled/rescheduled "
                + "meetings with meeting_date = today on eligible non-overdue prospects plus eligible non-overdue "
                + "leads without an active scheduled meeting whose next_plan_date (or fallback assignment date) = today.")
        private long todaysTask;
        @Schema(description = "Current eligible prospects with 0 completed eligible meetings during the previous "
                + "Monday-Sunday IST calendar week.")
        private long future7DaysTask;
        private MeetingPeriodMetrics meetings;
        private ClientConversionMetrics conversions;
        private ContactStatus30DaysMetrics last30DaysContactStatus;
        private long prospectsWithFourPlusMeetings;
        private List<WeeklyTrendPoint> weeklyConversionTrend;
        private List<WeeklyTrendPoint> weeklyConductedProspectTrend;
        private List<CumulativeMeetingThresholdPoint> cumulativeProspectMeetings;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Completed meeting counts per IST calendar window. "
            + "Counts ACTIVE non-deleted meetings with meeting_status = COMPLETED, meeting_conducted = CONDUCTED, "
            + "and meeting_mode in (PHYSICAL, ONLINE, PHONE); does NOT require Process Coordinator verification, "
            + "matching the SM dashboard completedMeetings definition.")
    public static class MeetingPeriodMetrics {
        private long today;
        private long thisWeek;
        private long thisMonth;
        private long lastMonth;
        private List<MonthlyTrendPoint> monthlyTrend;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClientConversionMetrics {
        private long thisWeek;
        private long thisMonth;
        private long lastMonth;
        private List<MonthlyTrendPoint> monthlyTrend;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ContactStatus30DaysMetrics {
        private long notMet;
        private long onceMet;
        private long twiceOrMoreMet;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyTrendPoint {
        private String month;
        private String label;
        private long count;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WeeklyTrendPoint {
        private java.time.LocalDate weekStart;
        private java.time.LocalDate weekEnd;
        private String label;
        private long count;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CumulativeMeetingThresholdPoint {
        private int threshold;
        private String label;
        private long count;
    }
}
