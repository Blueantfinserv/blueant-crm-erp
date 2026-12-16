package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.lead.enums.LeadPriority;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProspectDashboardItemResponse {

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

    private LocalDate assignmentDate;
    private LocalDateTime assignedAt;
    private LocalDate lastUpdatedDate;
    private boolean hasActiveMeetingTask;
    private LocalDate lastVerifiedDate;
    private boolean overdue;

    private long completedMeetingsLast30Days;
    private long completedMeetingsCount;
    private String contactStatus30Days;

    private LocalDate lastMeetingDate;
    private String lastRemarks;
    private LocalDate nextFollowupDate;
    private LocalDate dueDate;
    private Long activeMeetingId;
    private String activeMeetingCode;
    private String activeMeetingTitle;
    private Integer activeMeetingNumber;
    private MeetingStatus activeMeetingStatus;

    private LocalDateTime createdAt;
}
