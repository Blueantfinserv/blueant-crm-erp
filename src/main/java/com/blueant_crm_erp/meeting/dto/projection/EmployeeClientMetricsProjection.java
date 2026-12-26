package com.blueant_crm_erp.meeting.dto.projection;

import java.math.BigDecimal;

/**
 * Grouped per-employee RM/SC operational projection covering client portfolio,
 * client meetings, verified business generated (including date windows), lead
 * status pipeline breakdown, lifetime lead conversions, lead meeting updates,
 * and client follow-up workload.
 */
public record EmployeeClientMetricsProjection(
        Long employeeId,
        // Client portfolio
        long totalClients,
        long crmAssignedClients,
        long convertedClients,
        long activeClients,
        long inactiveClients,
        long suspendedClients,
        long pendingClientFollowups,
        long overdueClientFollowups,
        // Client meetings & verification
        long totalClientMeetings,
        long scheduledClientMeetings,
        long completedClientMeetings,
        long rescheduledClientMeetings,
        long cancelledClientMeetings,
        long noShowClientMeetings,
        long notConductedClientMeetings,
        long pendingClientMeetings,
        long pendingVerificationClientMeetings,
        long verifiedClientMeetings,
        long rejectedClientMeetings,
        long clarificationClientMeetings,
        long completedClientMeetingsToday,
        long completedClientMeetingsThisWeek,
        long completedClientMeetingsThisMonth,
        long completedClientMeetingsLastMonth,
        long completedClientMeetingsMonth0,
        long completedClientMeetingsMonth1,
        long completedClientMeetingsMonth2,
        long completedClientMeetingsMonth3,
        // Verified business generated
        BigDecimal totalBusinessGenerated,
        BigDecimal businessGeneratedToday,
        BigDecimal businessGeneratedThisWeek,
        BigDecimal businessGeneratedThisMonth,
        BigDecimal businessGeneratedLastMonth,
        BigDecimal businessGeneratedMonth0,
        BigDecimal businessGeneratedMonth1,
        BigDecimal businessGeneratedMonth2,
        BigDecimal businessGeneratedMonth3,
        // Lead pipeline breakdown, lifetime conversions & updates
        long totalAssignedLeads,
        long newLeads,
        long callingLeads,
        long followupPendingLeads,
        long meetingScheduledLeads,
        long meetingCompletedLeads,
        long activeWorkingLeads,
        long convertedStatusLeads,
        long totalLeadConversions,
        long leadConversionsThisMonth,
        long leadConversionsLastMonth,
        long leadMeetingUpdates,
        // Separated CRM newly registered clients calendar breakdown
        long newlyRegisteredClientsThisMonth,
        long newlyRegisteredClientsLastMonth,
        // Dynamic Contact Recency & Calendar Windows (ACTIVE clients + eligible conducted client meetings)
        long clientsNotMetDynamic,
        long clientsMetLastWeek,
        long clientsMetLast2Months,
        long last2MonthsTotalMeetings,
        long last2MonthsCompletedConducted,
        long last2MonthsScheduledOrRescheduled,
        long last2MonthsNotConductedOrCancelledOrNoShow
) {
}
