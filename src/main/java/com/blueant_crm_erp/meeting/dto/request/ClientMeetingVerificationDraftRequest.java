package com.blueant_crm_erp.meeting.dto.request;

import com.blueant_crm_erp.client.dto.ClientBusinessItemDto;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Partial/lenient PC verification draft request for Client Meetings.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientMeetingVerificationDraftRequest {

    private LocalDate newMeetingDate;

    private LocalTime meetingTime;

    private String blueantAppUsed;

    private String aloneWith;

    @Size(max = 100, message = "Person name cannot exceed 100 characters.")
    private String personName;

    @Size(max = 100, message = "Position cannot exceed 100 characters.")
    private String position;

    private String businessGenerated;

    private String investmentType;

    private List<String> businessTypes;

    private List<ClientBusinessItemDto> businessItems;

    private BigDecimal investmentAmount;

    @Size(max = 1000, message = "Remarks cannot exceed 1000 characters.")
    private String remarks;

    private LocalDate nextFollowupDate;

    private LocalDate meetingDate;

    @Size(max = 1000, message = "Rejection reason cannot exceed 1000 characters.")
    private String rejectionReason;
}
