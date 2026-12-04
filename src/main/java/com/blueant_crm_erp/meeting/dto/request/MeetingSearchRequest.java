package com.blueant_crm_erp.meeting.dto.request;

import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.meeting.enums.SalesRole;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MeetingSearchRequest {

    /**
     * Search keyword.
     *
     * Search By:
     * - Meeting Code
     * - Lead ID
     * - Client Name
     * - Mobile Number
     * - Employee Code
     * - Employee Name
     */
    @Size(max = 100, message = "Search keyword cannot exceed 100 characters.")
    private String keyword;

    private VerificationStatus verificationStatus;
    private Long salesPersonId;
    @Size(max = 100, message = "Sales person name cannot exceed 100 characters.")
    private String salesPersonName;

    @Size(max = 50, message = "Employee codes filter cannot exceed 50 items.")
    private List<@Size(max = 50, message = "Employee code cannot exceed 50 characters.") String> employeeCodes;

    @Size(max = 50, message = "Employee roles filter cannot exceed 50 items.")
    private List<SalesRole> employeeRoles;

    @Size(max = 50, message = "Meeting types filter cannot exceed 50 items.")
    private List<MeetingType> meetingTypes;

    @Size(max = 50, message = "Meeting titles filter cannot exceed 50 items.")
    private List<@Size(max = 100, message = "Meeting title cannot exceed 100 characters.") String> meetingTitles;

    @Size(max = 100, message = "Meeting title cannot exceed 100 characters.")
    private String meetingTitle;

    private LocalDate fromDate;
    private LocalDate toDate;

    private LocalDate verifiedFromDate;
    private LocalDate verifiedToDate;

    private LocalDate nextPlanDate;
    private LocalDate nextPlanFromDate;
    private LocalDate nextPlanToDate;

    @Size(max = 50, message = "Alone with filter cannot exceed 50 items.")
    private List<@Size(max = 30, message = "Alone with value cannot exceed 30 characters.") String> aloneWith;

    @Size(max = 50, message = "Meeting conducted filter cannot exceed 50 items.")
    private List<MeetingConductStatus> meetingConducted;

    @Size(max = 50, message = "Verification statuses filter cannot exceed 50 items.")
    private List<VerificationStatus> verificationStatuses;
}