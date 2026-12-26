package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse.MonthlyTrendPoint;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * RM_TL client portfolio, client-meeting, verified business-generated, follow-up,
 * and lead pipeline breakdown across directly reporting RMs and SCs.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientPortfolioMetrics {

    // --- Client Portfolio ---
    @Schema(description = "Total unique non-deleted clients owned via clients.sales_person_id (CRM-assigned + Lead-converted).")
    private long totalClients;

    @Schema(description = "Existing CRM/Admin-assigned clients where clients.lead_id IS NULL.")
    private long crmAssignedClients;

    @Schema(description = "Lead-converted clients owned via clients.sales_person_id where clients.lead_id IS NOT NULL.")
    private long convertedClients;

    private long activeClients;
    private long inactiveClients;
    private long suspendedClients;

    // --- Client Follow-up & Pending Workload ---
    private long pendingClientFollowups;
    private long overdueClientFollowups;
    private long pendingClientMeetings;

    // --- Client Meetings & Verification ---
    private long totalClientMeetings;
    private long scheduledClientMeetings;
    private long completedClientMeetings;
    private long rescheduledClientMeetings;
    private long cancelledClientMeetings;
    private long noShowClientMeetings;
    private long notConductedClientMeetings;

    private long pendingVerificationClientMeetings;
    private long verifiedClientMeetings;
    private long rejectedClientMeetings;
    private long clarificationClientMeetings;

    private long completedClientMeetingsToday;
    private long completedClientMeetingsThisWeek;
    private long completedClientMeetingsThisMonth;
    private long completedClientMeetingsLastMonth;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<MonthlyTrendPoint> clientMeetingMonthlyTrend;

    // --- Verified Business Generated ---
    @Schema(description = "Total verified business generated amount (INR) from current PC-verified client meetings. "
            + "Honors optional request fromDate/toDate (anchored on client_meetings.meeting_date) and meetingModes filters.")
    @Builder.Default
    private BigDecimal totalBusinessGenerated = BigDecimal.ZERO;

    @Schema(description = "Fixed current IST day verified business generated (client_meetings.meeting_date = today).")
    @Builder.Default
    private BigDecimal businessGeneratedToday = BigDecimal.ZERO;

    @Schema(description = "Fixed current IST week verified business generated (client_meetings.meeting_date within current week).")
    @Builder.Default
    private BigDecimal businessGeneratedThisWeek = BigDecimal.ZERO;

    @Schema(description = "Fixed current IST month verified business generated (client_meetings.meeting_date within current month).")
    @Builder.Default
    private BigDecimal businessGeneratedThisMonth = BigDecimal.ZERO;

    @Schema(description = "Fixed previous IST month verified business generated (client_meetings.meeting_date within previous month).")
    @Builder.Default
    private BigDecimal businessGeneratedLastMonth = BigDecimal.ZERO;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<MonthlyAmountTrendPoint> businessGeneratedMonthlyTrend;

    // --- Lead Pipeline Breakdown & Updates ---
    private long totalAssignedLeads;
    private long newLeads;
    private long callingLeads;
    private long followupPendingLeads;
    private long meetingScheduledLeads;
    private long meetingCompletedLeads;
    private long activeWorkingLeads;
    private long convertedStatusLeads;
    @Schema(description = "All-time Lead -> CONVERTED events attributed via leads.converted_sales_person_id "
            + "(converted_at IS NOT NULL AND is_deleted = 0).")
    private long totalLeadConversions;
    private long leadConversionsThisMonth;
    private long leadConversionsLastMonth;
    private double leadConversionRate;
    private long leadMeetingUpdates;

    // --- Separated Newly Registered Clients (CRM-assigned, lead_id IS NULL) ---
    @Schema(description = "Newly registered / CRM-assigned clients in the current IST calendar month "
            + "(clients.lead_id IS NULL, anchored on COALESCE(client_since, assignment_date, DATE(created_at))).")
    private long newlyRegisteredClientsThisMonth;
    @Schema(description = "Newly registered / CRM-assigned clients in the previous IST calendar month.")
    private long newlyRegisteredClientsLastMonth;

    // --- Dynamic Client Contact Recency & Calendar Windows ---
    @Schema(description = "Dynamic Client Contact Recency metrics computed strictly from non-deleted ACTIVE "
            + "clients (client_status = 'ACTIVE') and eligible conducted Client Meetings.")
    private ClientContactRecencySummary contactRecency;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MonthlyAmountTrendPoint {
        private String month;
        private String label;
        private BigDecimal amount;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClientContactRecencySummary {
        private int notMetWeeks;
        private LocalDate fromDate;
        private LocalDate toDate;
        private long eligibleContactClients;
        private long clientsNotMet;
        private long clientsMet;

        private LocalDate lastWeekFromDate;
        private LocalDate lastWeekToDate;
        private long clientsMetLastWeek;

        private LocalDate last2MonthsFromDate;
        private LocalDate last2MonthsToDate;
        private long clientsMetLast2Months;
        private long clientsNotMetLast2Months;
        private Last2MonthsMeetingStatusSummary last2MonthsMeetingStatus;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Last2MonthsMeetingStatusSummary {
        private long totalMeetings;
        private long completedConducted;
        private long scheduledOrRescheduled;
        private long notConductedOrCancelledOrNoShow;
    }
}
