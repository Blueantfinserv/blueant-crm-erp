-- ==============================================================================
-- V62: Drop redundant 4-column conversion index idx_leads_conv_sp_del_stat_at
--      from leads. Historical conversion queries filter on
--      (converted_sales_person_id, is_deleted, converted_at) without
--      lead_status, which is covered by V61 idx_leads_conv_sp_del_at.
-- Database: MySQL 8.0+ (InnoDB)
-- Safety: Metadata-guarded and idempotent when index is already absent.
-- ==============================================================================

DROP PROCEDURE IF EXISTS upgrade_v62_drop_redundant_conversion_index;

DELIMITER //

CREATE PROCEDURE upgrade_v62_drop_redundant_conversion_index()
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.STATISTICS
        WHERE table_schema = DATABASE()
          AND table_name = 'leads'
          AND index_name = 'idx_leads_conv_sp_del_stat_at'
    ) THEN
        DROP INDEX idx_leads_conv_sp_del_stat_at ON leads;
    END IF;
END //

DELIMITER ;

CALL upgrade_v62_drop_redundant_conversion_index();

DROP PROCEDURE IF EXISTS upgrade_v62_drop_redundant_conversion_index;
