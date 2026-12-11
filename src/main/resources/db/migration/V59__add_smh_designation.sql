-- ==============================================================================
-- V59: Add SMH (Sales Management Head) designation under the SALES department
-- Database: MySQL 8.0+ (InnoDB)
-- Safety:
--   - Resolves SALES department dynamically by code ('SALES'); never hardcodes IDs.
--   - Inserts SMH idempotently without modifying BH, TL, SM, or other designations.
--   - Does NOT modify BUSINESS_HEAD or SM_HEAD roles, permissions, or users.
-- ==============================================================================

INSERT INTO designations (
    code,
    name,
    description,
    remarks,
    department_id,
    hierarchy_level,
    display_order,
    status,
    is_deleted,
    created_at,
    created_by
)
SELECT
    'SMH',
    'Sales Management Head',
    'Sales Management Head Designation',
    'Standardized Designation Master',
    d.id,
    1,
    8,
    'ACTIVE',
    b'0',
    NOW(),
    'SYSTEM'
FROM departments d
WHERE d.code = 'SALES'
  AND d.is_deleted = b'0'
  AND NOT EXISTS (
      SELECT 1
      FROM designations existing
      WHERE existing.code = 'SMH'
         OR existing.name = 'Sales Management Head'
  )
LIMIT 1;
