-- ==============================================================================
-- V63: Add separate PC verification draft storage (Option A) with composite
--      Client Meeting verification attempt ownership integrity.
-- Database: MySQL 8.0+ (InnoDB)
-- Safety:
--   - Additive only; V1-V62 and existing verification tables/statuses untouched.
--   - Uses nullable active_lock_key UNIQUE constraint so only ONE ACTIVE draft
--     can exist per meeting while finalized/superseded history remains immutable.
-- ==============================================================================

ALTER TABLE client_meeting_verifications
    ADD CONSTRAINT uk_cl_verif_meeting_id_attempt
        UNIQUE (client_meeting_id, id, attempt_number);

CREATE TABLE pc_verification_drafts (
    id                             BIGINT        NOT NULL AUTO_INCREMENT,
    workflow_type                  VARCHAR(30)   NOT NULL,
    meeting_id                     BIGINT        NULL,
    client_meeting_id              BIGINT        NULL,
    client_meeting_verification_id BIGINT        NULL,
    verification_attempt_number    INT           NULL,
    meeting_code                   VARCHAR(50)   NOT NULL,
    draft_state                    VARCHAR(30)   NOT NULL DEFAULT 'ACTIVE',
    active_lock_key                VARCHAR(80)   NULL,
    payload_json                   LONGTEXT      NOT NULL,
    rejection_reason               VARCHAR(1000) NULL,
    saved_by                       VARCHAR(100)  NOT NULL,
    saved_at                       DATETIME(6)   NOT NULL,
    finalized_by                   VARCHAR(100)  NULL,
    finalized_at                   DATETIME(6)   NULL,

    -- BaseAuditEntity / BaseSoftDeleteEntity / BaseVersionEntity columns
    created_at                     DATETIME(6)   NOT NULL,
    created_by                     VARCHAR(100)  NOT NULL,
    updated_at                     DATETIME(6)   NULL,
    updated_by                     VARCHAR(100)  NULL,
    is_deleted                     TINYINT(1)    NOT NULL DEFAULT 0,
    deleted_at                     DATETIME(6)   NULL,
    deleted_by                     VARCHAR(100)  NULL,
    version                        BIGINT        NOT NULL DEFAULT 0,

    PRIMARY KEY (id),
    CONSTRAINT uk_pc_verif_draft_active_key UNIQUE (active_lock_key),
    CONSTRAINT fk_pc_draft_lead_meeting FOREIGN KEY (meeting_id) REFERENCES meetings(id),
    CONSTRAINT fk_pc_draft_client_meeting FOREIGN KEY (client_meeting_id) REFERENCES client_meetings(id),
    CONSTRAINT fk_pc_draft_client_verif FOREIGN KEY (client_meeting_verification_id) REFERENCES client_meeting_verifications(id),
    CONSTRAINT fk_pc_draft_client_verif_owner FOREIGN KEY (client_meeting_id, client_meeting_verification_id, verification_attempt_number)
        REFERENCES client_meeting_verifications(client_meeting_id, id, attempt_number),
    CONSTRAINT chk_pc_draft_workflow_target CHECK (
        (workflow_type = 'LEAD_MEETING'
            AND meeting_id IS NOT NULL
            AND client_meeting_id IS NULL
            AND client_meeting_verification_id IS NULL)
        OR
        (workflow_type = 'CLIENT_MEETING'
            AND client_meeting_id IS NOT NULL
            AND meeting_id IS NULL
            AND client_meeting_verification_id IS NOT NULL
            AND verification_attempt_number IS NOT NULL)
    ),
    INDEX idx_pc_draft_lead_meeting (meeting_id, draft_state, saved_at),
    INDEX idx_pc_draft_client_meeting (client_meeting_id, draft_state, saved_at),
    INDEX idx_pc_draft_client_verif (client_meeting_verification_id, draft_state),
    INDEX idx_pc_draft_code_state (meeting_code, draft_state)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
