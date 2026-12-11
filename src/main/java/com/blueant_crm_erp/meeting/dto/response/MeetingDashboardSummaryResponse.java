package com.blueant_crm_erp.meeting.dto.response;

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
}
