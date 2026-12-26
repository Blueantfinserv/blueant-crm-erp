-- ==============================================================================
-- BlueAnt CRM ERP - Schema Migration V66
-- Description: Enforce global database uniqueness on clients.pan_number and
--              clients.investwell_id while keeping both columns nullable to
--              preserve legacy Clients and pre-visit creation workflows.
--
-- Pre-conditions (must be verified on each target environment before running):
--   1. No duplicate non-null pan_number values (case-insensitive, trimmed).
--   2. No duplicate non-null investwell_id values (case-insensitive, trimmed).
--   3. No blank ('') strings in pan_number or investwell_id (use NULL).
-- ==============================================================================

ALTER TABLE clients
    DROP INDEX idx_client_pan,
    ADD CONSTRAINT uk_client_pan UNIQUE (pan_number),
    ADD CONSTRAINT uk_client_investwell_id UNIQUE (investwell_id);
