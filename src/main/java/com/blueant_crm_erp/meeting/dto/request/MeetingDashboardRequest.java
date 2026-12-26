package com.blueant_crm_erp.meeting.dto.request;

import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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

    @Size(max = 10, message = "Meeting modes filter cannot exceed 10 items.")
    private List<MeetingMode> meetingModes;

    @Size(max = 10, message = "Meeting conducted filter cannot exceed 10 items.")
    private List<MeetingConductStatus> meetingConducted;

    /**
     * When true, restricts meeting drill-downs/filters to eligible SM team members only
     * (excluding caller SM_TL / SM_HEAD own meetings). Null/false preserves combined scope.
     */
    private Boolean smOnly;

    private Long smEmployeeId;

    @Size(max = 50, message = "SM employee IDs filter cannot exceed 50 items.")
    private List<Long> smEmployeeIds;

    private Long smTlEmployeeId;

    @Size(max = 50, message = "SM TL employee IDs filter cannot exceed 50 items.")
    private List<Long> smTlEmployeeIds;

    private Long rmEmployeeId;

    @Size(max = 50, message = "RM employee IDs filter cannot exceed 50 items.")
    private List<Long> rmEmployeeIds;

    private Long scEmployeeId;

    @Size(max = 50, message = "SC employee IDs filter cannot exceed 50 items.")
    private List<Long> scEmployeeIds;

    @Min(value = 1, message = "Client business details limit must be at least 1.")
    @Max(value = 100, message = "Client business details limit cannot exceed 100.")
    private Integer clientBusinessLimit;

    @Schema(description = "Configurable rolling contact-recency threshold in weeks (1..104, default 8). "
            + "Evaluates inclusive [today - ((weeks * 7) - 1) .. today] in Asia/Kolkata.", example = "8")
    @Min(value = 1, message = "Not-met weeks threshold must be at least 1.")
    @Max(value = 104, message = "Not-met weeks threshold cannot exceed 104.")
    private Integer notMetWeeks;
}
