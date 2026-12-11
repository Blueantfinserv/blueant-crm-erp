package com.blueant_crm_erp.meeting.dto.request;

import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingDashboardRequest {

    @Size(max = 100, message = "Search keyword cannot exceed 100 characters.")
    private String keyword;

    private LocalDate fromDate;
    private LocalDate toDate;

    private MeetingStatus meetingStatus;

    @Size(max = 50, message = "Meeting statuses filter cannot exceed 50 items.")
    private List<MeetingStatus> meetingStatuses;

    private VerificationStatus verificationStatus;

    @Size(max = 50, message = "Verification statuses filter cannot exceed 50 items.")
    private List<VerificationStatus> verificationStatuses;

    @Size(max = 50, message = "Meeting types filter cannot exceed 50 items.")
    private List<MeetingType> meetingTypes;

    private Long smEmployeeId;

    @Size(max = 50, message = "SM employee IDs filter cannot exceed 50 items.")
    private List<Long> smEmployeeIds;

    private Long smTlEmployeeId;

    @Size(max = 50, message = "SM TL employee IDs filter cannot exceed 50 items.")
    private List<Long> smTlEmployeeIds;
}
