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
}
