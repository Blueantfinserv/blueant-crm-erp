package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.client.dto.response.ClientMeetingVerificationResponse;
import com.blueant_crm_erp.client.enums.ClientPaymentStatus;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Complete read-only 360-degree view of a single client for an authenticated RM_TL.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RmTlClient360Response {

    private ClientProfileSection client;
    private AssignmentSection assignment;
    private BusinessSummarySection businessSummary;
    private List<ClientMeetingItem> meetings;
    private List<ClientMeetingVerificationResponse> verificationHistory;
    private AuditSection audit;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClientProfileSection {
        private Long clientId;
        private Long leadId;
        private String clientOrigin;
        private String clientCode;
        private String clientName;
        private ClientStatus clientStatus;

        // Contact Details
        private String mobileNumber;
        private String alternateMobileNumber;
        private String email;
        private String speciality;
        private String location;
        private String clinicAddress;
        private String panNumber;
        private String city;
        private String state;
        private String pinCode;

        // Registration & Profile Details
        private LocalDate clientSince;
        private String clientSource;
        private String sourceDescription;
        private String createdByRole;
        private String applicationMode;
        private LocalDate applicationReceivedDate;
        private String investmentType;
        private String amc;
        private String scheme;
        private BigDecimal firstInvestmentAmount;
        private BigDecimal expectedMaxSIP;
        private String investwellId;
        private LocalDate clientReportDate;
        private ClientPaymentStatus paymentStatus;
        private BigDecimal paymentAmount;
        private LocalDate paymentDate;
        private String paymentReference;
        @JsonFormat(pattern = "yyyy-MM-dd")
        private LocalDate nextFollowupDate;
        private String bestTimeToMeet;
        private String remarks;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AssignmentSection {
        private Long currentOwnerEmployeeId;
        private String currentOwnerEmployeeCode;
        private String currentOwnerName;
        private String currentOwnerRole;

        private Long currentRmId;
        private String currentRmCode;
        private String currentRmName;

        private Long currentScId;
        private String currentScCode;
        private String currentScName;

        private LocalDate assignmentDate;
        private LocalDateTime assignedAt;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BusinessSummarySection {
        private BigDecimal totalEligibleVerifiedBusiness;
        private long businessGeneratingMeetingCount;
        private List<InvestmentTypeBreakdownItem> investmentTypeBreakdown;
        private List<BusinessItemBreakdownItem> businessItemBreakdown;
        private LocalDate firstBusinessDate;
        private LocalDate lastBusinessDate;
        private LocalDate appliedFromDate;
        private LocalDate appliedToDate;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InvestmentTypeBreakdownItem {
        private String investmentType;
        private long meetingCount;
        private BigDecimal totalAmount;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BusinessItemBreakdownItem {
        private String businessType;
        private String displayName;
        private long itemCount;
        private BigDecimal totalAmount;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ClientMeetingItem {
        private Long id;
        private String meetingCode;
        private Integer meetingNumber;
        private LocalDate meetingDate;
        private LocalTime meetingTime;
        private MeetingMode meetingMode;
        private String meetingLocation;
        private MeetingStatus meetingStatus;
        private MeetingConductStatus meetingConducted;
        private String clientMeetingStatus;
        private String aloneWith;
        private String personName;
        private String position;
        private String businessGenerated;
        private List<String> businessTypes;
        private String remarks;
        private String otherInfoNotes;
        private String clientRequirements;
        private String preferredInvestmentService;
        @JsonFormat(pattern = "yyyy-MM-dd")
        private LocalDate nextFollowupDate;
        @JsonFormat(pattern = "yyyy-MM-dd")
        private LocalDate nextPlanDate;
        private LocalTime nextPlanTime;
        private Boolean verifiedByPc;
        private VerificationStatus currentVerificationStatus;

        // Historical attribution of the employee who held/was assigned to this meeting
        private Long assignedEmployeeId;
        private String assignedEmployeeCode;
        private String assignedEmployeeName;
        private String assignedEmployeeRole;

        private LocalDateTime createdAt;
        private String createdBy;
        private LocalDateTime updatedAt;
        private String updatedBy;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AuditSection {
        private LocalDateTime createdAt;
        private String createdBy;
        private LocalDateTime updatedAt;
        private String updatedBy;
    }
}
