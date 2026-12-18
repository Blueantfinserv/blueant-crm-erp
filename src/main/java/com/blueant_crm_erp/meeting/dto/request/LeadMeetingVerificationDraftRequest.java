package com.blueant_crm_erp.meeting.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Partial/lenient PC verification draft request for Lead Meetings.
 * Does not require {@code meetingTiming} so PC can save incremental progress.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeadMeetingVerificationDraftRequest {

    @Size(max = 1000, message = "Remarks cannot exceed 1000 characters.")
    private String remarks;

    private String aloneWith;

    @Size(max = 100, message = "Person name cannot exceed 100 characters.")
    private String personName;

    @Size(max = 100, message = "Position cannot exceed 100 characters.")
    private String position;

    @Min(value = 18, message = "Client age must be at least 18.")
    @Max(value = 120, message = "Client age must be at most 120.")
    private Integer clientAge;

    private String maritalStatus;

    private String profession;

    @Email(message = "Invalid email format.")
    private String email;

    private String companyName;

    private Boolean anyChildren;

    private Integer numberOfChildren;

    private Boolean previousInvestment;

    @JsonAlias({"date", "meeting_date", "actualMeetingDate"})
    private LocalDate meetingDate;

    private LocalTime meetingTiming;

    private String ageGroup;

    private String existingSip;

    @Size(max = 255, message = "Profession detail cannot exceed 255 characters.")
    private String professionDetail;

    private String bestTimeForMeeting;

    private String meetingWith;

    @Size(max = 1000, message = "Rejection reason cannot exceed 1000 characters.")
    private String rejectionReason;
}
