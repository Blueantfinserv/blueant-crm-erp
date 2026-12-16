package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversionDashboardItemResponse {

    private Long leadId;
    private String leadCode;
    private String uniqueLeadId;
    private String clientName;
    private String mobileNumber;
    private String email;
    private String location;

    private LeadStatus leadStatus;
    private LeadStage leadStage;

    private LocalDateTime convertedAt;
    private Long convertedSalesPersonId;
    private String convertedEmployeeCode;
    private String convertedEmployeeName;

    private Long assignedSalesPersonId;
    private String assignedEmployeeCode;
    private String assignedEmployeeName;

    private Long clientId;
    private String clientCode;
    private String lastRemarks;
    private long completedMeetingsCount;
}
