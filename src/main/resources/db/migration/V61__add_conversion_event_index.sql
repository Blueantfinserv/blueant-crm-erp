-- ==============================================================================
-- V61: Add composite index on leads (converted_sales_person_id, is_deleted,
--      converted_at) so historical conversion event queries remain indexed
--      even when lead_status later changes (e.g. TRANSFERRED).
-- Database: MySQL 8.0+ (InnoDB)
-- Safety: Additive and idempotent.
-- ==============================================================================

DROP PROCEDURE IF EXISTS upgrade_v61_conversion_event_index;

DELIMITER //

CREATE PROCEDURE upgrade_v61_conversion_event_index()
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'leads'
          AND index_name = 'idx_leads_conv_sp_del_at'
    ) THEN
        CREATE INDEX idx_leads_conv_sp_del_at
            ON leads (converted_sales_person_id, is_deleted, converted_at);
    END IF;
END //

DELIMITER ;

CALL upgrade_v61_conversion_event_index();

DROP PROCEDURE IF EXISTS upgrade_v61_conversion_event_index;
