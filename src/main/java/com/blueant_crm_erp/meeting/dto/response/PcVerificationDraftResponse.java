package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.meeting.enums.PcVerificationDraftState;
import com.blueant_crm_erp.meeting.enums.PcVerificationWorkflowType;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PcVerificationDraftResponse<T> {

    private PcVerificationWorkflowType workflowType;
    private String meetingCode;
    private Integer verificationAttemptNumber;
    private VerificationStatus verificationStatus;
    private boolean hasDraft;
    private PcVerificationDraftState draftState;
    private String savedBy;
    private LocalDateTime savedAt;
    private String rejectionReason;
    private T draftData;
}
