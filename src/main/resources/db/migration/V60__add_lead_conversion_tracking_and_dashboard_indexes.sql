-- ==============================================================================
-- V60: Add immutable Lead conversion event tracking (converted_at,
--      converted_sales_person_id) and composite indexes for Sales TL
--      dashboard aggregations and drill-downs.
-- Database: MySQL 8.0+ (InnoDB)
-- Safety:
--   - Additive only; preserves all existing rows and data.
--   - Does NOT backfill or fabricate historical converted_at timestamps;
--     pre-existing CONVERTED leads retain converted_at = NULL.
--   - Idempotent via information_schema checks.
-- ==============================================================================

DROP PROCEDURE IF EXISTS upgrade_v60_sales_tl_dashboard;

DELIMITER //

CREATE PROCEDURE upgrade_v60_sales_tl_dashboard()
BEGIN
    -- 1. Add leads.converted_at (nullable DATETIME(6))
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE table_schema = DATABASE()
          AND table_name = 'leads'
          AND column_name = 'converted_at'
    ) THEN
        ALTER TABLE leads
            ADD COLUMN converted_at DATETIME(6) NULL;
    END IF;

    -- 2. Add leads.converted_sales_person_id (nullable BIGINT FK to users.id)
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE table_schema = DATABASE()
          AND table_name = 'leads'
          AND column_name = 'converted_sales_person_id'
    ) THEN
        ALTER TABLE leads
            ADD COLUMN converted_sales_person_id BIGINT NULL;
    END IF;

    -- 3. Add FK constraint fk_lead_converted_sales_person
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
        WHERE table_schema = DATABASE()
          AND table_name = 'leads'
          AND constraint_name = 'fk_lead_converted_sales_person'
    ) THEN
        ALTER TABLE leads
            ADD CONSTRAINT fk_lead_converted_sales_person
            FOREIGN KEY (converted_sales_person_id) REFERENCES users (id);
    END IF;

    -- 4. Index for Clients Made conversion period aggregations & drill-down
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'leads'
          AND index_name = 'idx_leads_conv_sp_del_stat_at'
    ) THEN
        CREATE INDEX idx_leads_conv_sp_del_stat_at
            ON leads (converted_sales_person_id, is_deleted, lead_status, converted_at);
    END IF;

    -- 5. Index for eligible prospects, Pending/Overdue, and prospect drill-downs
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'leads'
          AND index_name = 'idx_leads_sp_del_stat_dup'
    ) THEN
        CREATE INDEX idx_leads_sp_del_stat_dup
            ON leads (assigned_sales_person_id, is_deleted, lead_status, duplicate_lead_status, id);
    END IF;

    -- 6. Index for per-lead completed meeting counts (30-day & 4+ lifetime)
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'meetings'
          AND index_name = 'idx_meetings_lead_del_stat_mstat_cond_date'
    ) THEN
        CREATE INDEX idx_meetings_lead_del_stat_mstat_cond_date
            ON meetings (lead_id, is_deleted, status, meeting_status, meeting_conducted, meeting_date, meeting_mode);
    END IF;

    -- 7. Index for employee-scoped completed meeting period & trend counts
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'meetings'
          AND index_name = 'idx_meetings_emp_del_stat_mstat_date'
    ) THEN
        CREATE INDEX idx_meetings_emp_del_stat_mstat_date
            ON meetings (assigned_employee_id, is_deleted, status, meeting_status, meeting_conducted, meeting_date, meeting_mode);
    END IF;

    -- 8. Covering index for MAX(verified_at) on PC-verified meetings
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'meeting_verifications'
          AND index_name = 'idx_mv_meeting_vstatus_vat'
    ) THEN
        CREATE INDEX idx_mv_meeting_vstatus_vat
            ON meeting_verifications (meeting_id, verification_status, verified_at, is_deleted);
    END IF;
END //

DELIMITER ;

CALL upgrade_v60_sales_tl_dashboard();

DROP PROCEDURE IF EXISTS upgrade_v60_sales_tl_dashboard;
