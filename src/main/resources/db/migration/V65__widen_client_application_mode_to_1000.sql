-- ==============================================================================
-- BlueAnt CRM ERP - Schema Migration V65
-- Description: Widen clients.application_mode from VARCHAR(50) to VARCHAR(1000)
--              for Client Creation compatibility (CreateClientRegistrationRequest).
--              Version V65 avoids collision with V55-V64 on the testing branch.
-- ==============================================================================

ALTER TABLE clients
    MODIFY COLUMN application_mode VARCHAR(1000) NULL;
