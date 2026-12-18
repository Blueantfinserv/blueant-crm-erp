package com.blueant_crm_erp.meeting.entity;

import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.common.base.BaseVersionEntity;
import com.blueant_crm_erp.meeting.enums.PcVerificationDraftState;
import com.blueant_crm_erp.meeting.enums.PcVerificationWorkflowType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

@Entity
@Table(name = "pc_verification_drafts",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_pc_verif_draft_active_key", columnNames = "active_lock_key")
        },
        indexes = {
                @Index(name = "idx_pc_draft_lead_meeting", columnList = "meeting_id, draft_state, saved_at"),
                @Index(name = "idx_pc_draft_client_meeting", columnList = "client_meeting_id, draft_state, saved_at"),
                @Index(name = "idx_pc_draft_client_verif", columnList = "client_meeting_verification_id, draft_state"),
                @Index(name = "idx_pc_draft_code_state", columnList = "meeting_code, draft_state")
        }
)
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class PcVerificationDraft extends BaseVersionEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "workflow_type", nullable = false, length = 30)
    private PcVerificationWorkflowType workflowType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "meeting_id", foreignKey = @ForeignKey(name = "fk_pc_draft_lead_meeting"))
    private Meeting meeting;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_meeting_id", foreignKey = @ForeignKey(name = "fk_pc_draft_client_meeting"))
    private ClientMeeting clientMeeting;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_meeting_verification_id", foreignKey = @ForeignKey(name = "fk_pc_draft_client_verif"))
    private ClientMeetingVerification clientMeetingVerification;

    @Column(name = "verification_attempt_number")
    private Integer verificationAttemptNumber;

    @Column(name = "meeting_code", nullable = false, length = 50)
    private String meetingCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "draft_state", nullable = false, length = 30)
    @Builder.Default
    private PcVerificationDraftState draftState = PcVerificationDraftState.ACTIVE;

    @Column(name = "active_lock_key", length = 80)
    private String activeLockKey;

    @Lob
    @Column(name = "payload_json", nullable = false, columnDefinition = "LONGTEXT")
    private String payloadJson;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    @Column(name = "saved_by", nullable = false, length = 100)
    private String savedBy;

    @Column(name = "saved_at", nullable = false)
    private LocalDateTime savedAt;

    @Column(name = "finalized_by", length = 100)
    private String finalizedBy;

    @Column(name = "finalized_at")
    private LocalDateTime finalizedAt;
}
