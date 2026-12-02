--QC harvest batch
--Kiểm tra các table
SELECT
    table_name,
    column_name,
    data_type
FROM information_schema.columns
WHERE table_schema = 'public'
  AND table_name IN (
      'users',
      'organizations',
      'organization_memberships',
      'plot_assignments',
      'plots',
      'farming_logs',
      'farming_log_photos',
      'farming_log_locations'
  )
ORDER BY table_name, ordinal_position;

--Kiểm tra role 
SELECT
    u.id AS user_id,
    m.organization_id,
    m.role,
    m.is_active,
    p.id AS plot_id,
    p.plot_code,
    pa.ended_at
FROM users u
JOIN organization_memberships m
    ON m.user_id = u.id
JOIN plot_assignments pa
    ON pa.membership_id = m.id
   AND pa.organization_id = m.organization_id
JOIN plots p
    ON p.id = pa.plot_id
   AND p.organization_id = pa.organization_id
WHERE m.role = 'QC'
ORDER BY u.id;

select * from organizations
select * from users
select * from farming_logs

