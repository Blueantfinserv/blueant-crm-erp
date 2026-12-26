package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.meeting.dto.response.ClientPortfolioMetrics.ClientContactRecencySummary;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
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

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Aggregated client metrics for directly reporting RELATIONSHIP_MANAGER members (RM_TL only).")
    private ClientPortfolioMetrics rmTeamClientMetrics;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Aggregated client metrics for directly reporting SALES_COORDINATOR members (RM_TL only).")
    private ClientPortfolioMetrics scTeamClientMetrics;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Combined client metrics across authorized RM + SC members without double counting (RM_TL only).")
    private ClientPortfolioMetrics combinedTeamClientMetrics;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Consolidated RM_TL Executive Summary scoped strictly to active directly reporting RM + SC members (RM_TL only).")
    private RmTlExecutiveSummary executiveSummary;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RmTlExecutiveSummary {
        private int activeRmCount;
        private int activeScCount;

        // Leads & Conversions (RM + SC)
        private long totalLeads;
        private long totalAssignedLeads;
        @Schema(description = "All-time Lead -> CONVERTED events attributed via leads.converted_sales_person_id "
                + "(converted_at IS NOT NULL AND is_deleted = 0). Monthly conversion metrics remain in teamMetrics.conversions.")
        private long totalLeadConversions;
        private long leadConversionsThisMonth;
        private long leadConversionsLastMonth;
        private double leadConversionRate;
        private long newLeads;
        private long callingLeads;
        private long followupPendingLeads;
        private long meetingScheduledLeads;
        private long meetingCompletedLeads;
        private long convertedStatusLeads;

        // Clients (RM + SC, RM_TL owns zero clients)
        private long totalClients;
        private long crmAssignedClients;
        private long leadConvertedClients;
        private long newlyRegisteredClientsTotal;
        private long newlyRegisteredClientsThisMonth;
        private long newlyRegisteredClientsLastMonth;
        private long activeClients;
        private long inactiveClients;
        private long suspendedClients;

        @Schema(description = "Dynamic Client Contact Recency & calendar-period summary for ACTIVE RM+SC clients.")
        private ClientContactRecencySummary contactRecency;

        // Lead Meetings (RM + SC)
        private long totalLeadMeetings;
        private long scheduledLeadMeetings;
        private long completedLeadMeetings;
        private long notConductedLeadMeetings;
        private long leadMeetingUpdates;

        // Client Meetings & Verification (RM + SC clients)
        @Schema(description = "Client meeting count filtered by optional request fromDate/toDate (cm.meeting_date) and meetingModes.")
        private long totalClientMeetings;
        private long scheduledClientMeetings;
        private long completedClientMeetings;
        private long notConductedClientMeetings;
        private long pendingVerificationClientMeetings;
        private long verifiedClientMeetings;
        private long rejectedClientMeetings;
        private long clarificationClientMeetings;

        // Verified Business Generated (RM + SC clients)
        @Schema(description = "Verified business generated (INR) anchored on cm.meeting_date for current VERIFIED client_meeting_verifications; "
                + "filtered by optional request fromDate/toDate and meetingModes.")
        private BigDecimal totalBusinessGenerated;
        @Schema(description = "Fixed current IST day verified business generated (cm.meeting_date = today).")
        private BigDecimal businessGeneratedToday;
        @Schema(description = "Fixed current IST week verified business generated (cm.meeting_date within current week).")
        private BigDecimal businessGeneratedThisWeek;
        @Schema(description = "Fixed current IST month verified business generated (cm.meeting_date within current month).")
        private BigDecimal businessGeneratedThisMonth;
        @Schema(description = "Fixed previous IST month verified business generated (cm.meeting_date within previous month).")
        private BigDecimal businessGeneratedLastMonth;

        // Operational Workload & Follow-ups (RM + SC)
        private long pendingLeadFollowups;
        private long overdueLeadFollowups;
        private long pendingLeadTasks;
        private long todaysLeadTasks;
        private long pendingClientFollowups;
        private long overdueClientFollowups;
        private long pendingClientMeetings;
    }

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
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private ClientPortfolioMetrics clientPortfolioMetrics;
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
