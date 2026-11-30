--Công việc thực hiện trên mobile //
SELECT
    id,
    client_log_id,
    activity_type
FROM farming_logs
ORDER BY id DESC
LIMIT 10;

--Kiểm tra các version
SELECT installed_rank, version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;

--Kiểm tra V4 sau khi chạy lệnh maven wrapper để update trên pg
--./mvnw.cmd test

--Tìm nhật ký đã đồng bộ
SELECT
    l.id AS log_id,
    l.farmer_user_id,
    l.activity_type,
    p.id AS photo_id,
    p.file_name
FROM farming_logs l
JOIN farming_log_photos p
    ON p.farming_log_id = l.id
ORDER BY l.id DESC;

