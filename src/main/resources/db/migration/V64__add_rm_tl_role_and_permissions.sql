-- ==============================================================================
-- V64: Add RM_TL (Relationship Manager Team Leader) role and granular
--      Meeting Dashboard read/team permissions.
-- Database: MySQL 8.0+ (InnoDB)
-- Safety:
--   - Idempotent inserts; never modifies existing roles, designations, or users.
--   - Does NOT modify SALES_MANAGER, SM_TL, SM_HEAD, BUSINESS_HEAD,
--     RELATIONSHIP_MANAGER, or SALES_COORDINATOR roles or assignments.
--   - Does NOT populate reporting_manager_id on existing users.
-- ==============================================================================

-- 1. Create RM_TL role idempotently
INSERT INTO roles (
    code, name, description, remarks, status,
    system_role, default_role, display_order,
    is_deleted, created_at, created_by
)
SELECT
    'RM_TL',
    'Relationship Manager Team Leader',
    'Manages and views meeting dashboard data for assigned Relationship Manager and Sales Coordinator team members.',
    'System Bootstrapped',
    'ACTIVE',
    b'1',
    b'0',
    11,
    b'0',
    NOW(),
    'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code = 'RM_TL');

-- 2. Map baseline *_READ permissions to RM_TL (matching SM_TL read-only baseline;
--    excludes MEETING_VERIFY, MEETING_DELETE, PHYSICAL_LEAD_ASSIGN, MEETING_DASHBOARD_HIERARCHY)
INSERT INTO role_permissions (role_id, permission_id, is_deleted, created_at, created_by)
SELECT r.id, p.id, b'0', NOW(), 'SYSTEM'
FROM roles r
JOIN permissions p ON p.code LIKE '%\_READ' ESCAPE '\\'
WHERE r.code = 'RM_TL'
  AND p.is_deleted = b'0'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id AND rp.is_deleted = b'0'
  );

-- 3. Map granular Meeting Dashboard permissions (matching SM_TL team dashboard scope)
INSERT INTO role_permissions (role_id, permission_id, is_deleted, created_at, created_by)
SELECT r.id, p.id, b'0', NOW(), 'SYSTEM'
FROM roles r
JOIN permissions p ON p.code IN (
    'MEETING_DASHBOARD_OWN',
    'MEETING_DASHBOARD_TEAM',
    'MEETING_TEAM_MEMBER_VIEW'
)
WHERE r.code = 'RM_TL'
  AND p.is_deleted = b'0'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id AND rp.is_deleted = b'0'
  );
