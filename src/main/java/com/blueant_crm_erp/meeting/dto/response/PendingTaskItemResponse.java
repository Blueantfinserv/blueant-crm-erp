package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.lead.enums.LeadPriority;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Unified task-level item matching {@code pendingTask} and {@code todaysTask} cards.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingTaskItemResponse {

    private String taskType;

    private Long leadId;
    private String leadCode;
    private String uniqueLeadId;
    private String clientName;
    private String mobileNumber;
    private String email;
    private String location;

    private LeadStatus leadStatus;
    private LeadStage leadStage;
    private LeadPriority priority;

    private Long assignedSalesPersonId;
    private String assignedEmployeeCode;
    private String assignedEmployeeName;

    private Long meetingId;
    private String meetingCode;
    private String meetingTitle;
    private Integer meetingNumber;
    private MeetingType meetingType;
    private MeetingMode meetingMode;
    private MeetingStatus meetingStatus;
    private LocalDate meetingDate;
    private LocalTime meetingTime;

    private LocalDate dueDate;
    private LocalDate nextFollowupDate;
    private LocalDate lastMeetingDate;
    private String lastRemarks;
    private LocalDate assignmentDate;
    private LocalDateTime assignedAt;
    private LocalDate lastUpdatedDate;
    private long completedMeetingsCount;
}
