-- ==============================================================================
-- V58: Add SM_HEAD role, rename TEAM_LEADER (ID 5) to SM_TL in-place,
--      add granular Meeting Dashboard permissions, and hierarchy/meeting indexes.
-- Database: MySQL 8.0+ (InnoDB)
-- Safety:
--   - Preserves roles.id = 5, status, existing role_permissions, and user FKs.
--   - Preserves SALES_MANAGER (id = 7) and BUSINESS_HEAD (id = 3) untouched.
--   - Does NOT modify reporting_manager_id on existing users.
-- ==============================================================================

-- 1. Update existing TEAM_LEADER role in-place to SM_TL (preserving primary key & mappings)
UPDATE roles
SET code        = 'SM_TL',
    name        = 'Sales Manager Team Leader',
    description = 'Manages assigned Sales Manager team members.',
    updated_at  = NOW(),
    updated_by  = 'SYSTEM'
WHERE code = 'TEAM_LEADER'
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT id FROM roles WHERE code = 'SM_TL') existing_sm_tl
  );

-- Fallback insert for fresh environments where TEAM_LEADER was never seeded
INSERT INTO roles (
    code, name, description, remarks, status,
    system_role, default_role, display_order,
    is_deleted, created_at, created_by
)
SELECT
    'SM_TL',
    'Sales Manager Team Leader',
    'Manages assigned Sales Manager team members.',
    'System Bootstrapped',
    'ACTIVE',
    b'1',
    b'0',
    5,
    b'0',
    NOW(),
    'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code = 'SM_TL');

-- 2. Create SM_HEAD role idempotently (separate from BUSINESS_HEAD)
INSERT INTO roles (
    code, name, description, remarks, status,
    system_role, default_role, display_order,
    is_deleted, created_at, created_by
)
SELECT
    'SM_HEAD',
    'Sales Manager Head',
    'Manages assigned SM_TL teams and their Sales Manager members.',
    'System Bootstrapped',
    'ACTIVE',
    b'1',
    b'0',
    10,
    b'0',
    NOW(),
    'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code = 'SM_HEAD');

-- 3. Create minimal granular Meeting Dashboard permissions idempotently
INSERT INTO permissions (
    code, name, module, description, remarks, status,
    system_permission, display_order,
    is_deleted, created_at, created_by
)
SELECT 'MEETING_DASHBOARD_OWN', 'View Own Meeting Dashboard', 'MEETING',
       'View own authorized Prospect Meeting dashboard metrics and records.',
       'System Bootstrapped', 'ACTIVE', b'1', 0, b'0', NOW(), 'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'MEETING_DASHBOARD_OWN');

INSERT INTO permissions (
    code, name, module, description, remarks, status,
    system_permission, display_order,
    is_deleted, created_at, created_by
)
SELECT 'MEETING_DASHBOARD_TEAM', 'View Team Meeting Dashboard', 'MEETING',
       'View Prospect Meeting dashboard metrics and records for direct SM team members.',
       'System Bootstrapped', 'ACTIVE', b'1', 0, b'0', NOW(), 'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'MEETING_DASHBOARD_TEAM');

INSERT INTO permissions (
    code, name, module, description, remarks, status,
    system_permission, display_order,
    is_deleted, created_at, created_by
)
SELECT 'MEETING_DASHBOARD_HIERARCHY', 'View Hierarchy Meeting Dashboard', 'MEETING',
       'View Prospect Meeting dashboard metrics and records across SM_TL and SM hierarchy.',
       'System Bootstrapped', 'ACTIVE', b'1', 0, b'0', NOW(), 'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'MEETING_DASHBOARD_HIERARCHY');

INSERT INTO permissions (
    code, name, module, description, remarks, status,
    system_permission, display_order,
    is_deleted, created_at, created_by
)
SELECT 'MEETING_TEAM_MEMBER_VIEW', 'View Team Member Meeting Metrics', 'MEETING',
       'View individual SM member meeting statistics within authorized team or hierarchy.',
       'System Bootstrapped', 'ACTIVE', b'1', 0, b'0', NOW(), 'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'MEETING_TEAM_MEMBER_VIEW');

INSERT INTO permissions (
    code, name, module, description, remarks, status,
    system_permission, display_order,
    is_deleted, created_at, created_by
)
SELECT 'MEETING_TL_MEMBER_VIEW', 'View SM TL Team Metrics', 'MEETING',
       'View individual SM_TL team statistics within authorized hierarchy.',
       'System Bootstrapped', 'ACTIVE', b'1', 0, b'0', NOW(), 'SYSTEM'
WHERE NOT EXISTS (SELECT 1 FROM permissions WHERE code = 'MEETING_TL_MEMBER_VIEW');

-- 4. Map baseline *_READ permissions to SM_HEAD (matching SM_TL read-only baseline;
--    excludes MEETING_VERIFY, MEETING_DELETE, PHYSICAL_LEAD_ASSIGN)
INSERT INTO role_permissions (role_id, permission_id, is_deleted, created_at, created_by)
SELECT r.id, p.id, b'0', NOW(), 'SYSTEM'
FROM roles r
JOIN permissions p ON p.code LIKE '%\_READ' ESCAPE '\\'
WHERE r.code = 'SM_HEAD'
  AND p.is_deleted = b'0'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id AND rp.is_deleted = b'0'
  );

-- 5. Map Meeting Dashboard permissions to SM_TL, SM_HEAD, ADMIN, SUPER_ADMIN ONLY.
--    SALES_MANAGER (id = 7) and BUSINESS_HEAD (id = 3) remain completely untouched.
INSERT INTO role_permissions (role_id, permission_id, is_deleted, created_at, created_by)
SELECT r.id, p.id, b'0', NOW(), 'SYSTEM'
FROM roles r
JOIN permissions p ON p.code IN (
    'MEETING_DASHBOARD_OWN',
    'MEETING_DASHBOARD_TEAM',
    'MEETING_TEAM_MEMBER_VIEW'
)
WHERE r.code = 'SM_TL'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id AND rp.is_deleted = b'0'
  );

INSERT INTO role_permissions (role_id, permission_id, is_deleted, created_at, created_by)
SELECT r.id, p.id, b'0', NOW(), 'SYSTEM'
FROM roles r
JOIN permissions p ON p.code IN (
    'MEETING_DASHBOARD_OWN',
    'MEETING_DASHBOARD_TEAM',
    'MEETING_DASHBOARD_HIERARCHY',
    'MEETING_TEAM_MEMBER_VIEW',
    'MEETING_TL_MEMBER_VIEW'
)
WHERE r.code IN ('SM_HEAD', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id AND rp.is_deleted = b'0'
  );

-- 6. Composite indexes for hierarchy scope resolution and employee-scoped dashboard aggregations
SET @idx_users_rm := (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'users'
      AND index_name = 'idx_users_rm_role_del_status'
);
SET @sql_users_rm := IF(
    @idx_users_rm = 0,
    'CREATE INDEX idx_users_rm_role_del_status ON users (reporting_manager_id, is_deleted, status, role_id)',
    'SELECT 1'
);
PREPARE stmt_users_rm FROM @sql_users_rm;
EXECUTE stmt_users_rm;
DEALLOCATE PREPARE stmt_users_rm;

SET @idx_meetings_dash := (
    SELECT COUNT(*) FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'meetings'
      AND index_name = 'idx_meetings_emp_status_date_mstatus'
);
SET @sql_meetings_dash := IF(
    @idx_meetings_dash = 0,
    'CREATE INDEX idx_meetings_emp_status_date_mstatus ON meetings (assigned_employee_id, status, meeting_date, meeting_status)',
    'SELECT 1'
);
PREPARE stmt_meetings_dash FROM @sql_meetings_dash;
EXECUTE stmt_meetings_dash;
DEALLOCATE PREPARE stmt_meetings_dash;
