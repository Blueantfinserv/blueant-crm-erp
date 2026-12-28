-- ==============================================================================
-- V67: Add justified composite/covering indexes for RM_TL Dashboard Analytics
--      and historical client assignment point-in-time lookups.
-- Database: MySQL 8.0+ (InnoDB)
-- Safety:
--   - Additive only; idempotent via information_schema.STATISTICS checks.
--   - Does NOT modify existing migrations, constraints, or row data.
--   - Excludes redundant indexes already present on leads (V61) and meetings (V60).
-- ==============================================================================

DROP PROCEDURE IF EXISTS upgrade_v67_rm_tl_analytics_indexes;

DELIMITER //

CREATE PROCEDURE upgrade_v67_rm_tl_analytics_indexes()
BEGIN
    -- 1. Point-in-time month-end client ownership reconstruction without filesort
    --    Supports: WHERE client_id = ? AND assignment_date <= ? ORDER BY assignment_date DESC, assigned_at DESC, id DESC
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'client_assignment_histories'
          AND index_name = 'idx_cl_hist_client_date_at_id'
    ) THEN
        CREATE INDEX idx_cl_hist_client_date_at_id
            ON client_assignment_histories (client_id, assignment_date, assigned_at, id);
    END IF;

    -- 2. Historical assignment lookup by assigned owner and effective date
    --    Supports: WHERE assigned_to_user_id IN (...) AND assignment_date <= ?
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'client_assignment_histories'
          AND index_name = 'idx_cl_hist_to_user_date'
    ) THEN
        CREATE INDEX idx_cl_hist_to_user_date
            ON client_assignment_histories (assigned_to_user_id, assignment_date, client_id);
    END IF;

    -- 3. Client meetings scoped by employee, soft-delete, status, conducted, date, mode
    --    Supports: 12-month conducted Client Meeting trend & WTD/YTD/monthly business queries
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'client_meetings'
          AND index_name = 'idx_cl_meeting_emp_del_stat_cond_date_mode'
    ) THEN
        CREATE INDEX idx_cl_meeting_emp_del_stat_cond_date_mode
            ON client_meetings (assigned_employee_id, is_deleted, meeting_status, meeting_conducted, meeting_date, meeting_mode);
    END IF;

    -- 4. Client meetings contact coverage scan across 12-month calendar window
    --    Supports: WHERE is_deleted = 0 AND meeting_status = 'COMPLETED' AND meeting_conducted = 'CONDUCTED'
    --              AND meeting_date BETWEEN ? AND ? AND meeting_mode IN (...)
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'client_meetings'
          AND index_name = 'idx_cl_meeting_del_stat_cond_date_client'
    ) THEN
        CREATE INDEX idx_cl_meeting_del_stat_cond_date_client
            ON client_meetings (is_deleted, meeting_status, meeting_conducted, meeting_date, meeting_mode, client_id);
    END IF;

    -- 5. Current verified verification attempt lookup (covering index for MAX(id) & status filter)
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'client_meeting_verifications'
          AND index_name = 'idx_cl_verif_meeting_curr_del_status_id'
    ) THEN
        CREATE INDEX idx_cl_verif_meeting_curr_del_status_id
            ON client_meeting_verifications (client_meeting_id, is_current, is_deleted, verification_status, id);
    END IF;

    -- 6. Covering index for category-wise business item sums & NULL-amount checks
    --    (Existing uk_cl_verif_item_type covers (verif_id, business_type) without amount)
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'client_meeting_verification_business_items'
          AND index_name = 'idx_cl_verif_item_verif_type_amt'
    ) THEN
        CREATE INDEX idx_cl_verif_item_verif_type_amt
            ON client_meeting_verification_business_items (client_meeting_verification_id, business_type, amount);
    END IF;

    -- 7. Legacy CONVERTED lead fallback lookup for conversion meetings
    --    Supports: WHERE lead_id = ? AND is_deleted = 0 AND lead_status IN ('CONVERTED_CLIENT', 'ALREADY_CLIENT')
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'meetings'
          AND index_name = 'idx_meetings_lead_del_lstat_date'
    ) THEN
        CREATE INDEX idx_meetings_lead_del_lstat_date
            ON meetings (lead_id, is_deleted, lead_status, meeting_date);
    END IF;
END //

DELIMITER ;

CALL upgrade_v67_rm_tl_analytics_indexes();

DROP PROCEDURE IF EXISTS upgrade_v67_rm_tl_analytics_indexes;
