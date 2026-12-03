--Harvest batch

--Kiểm tra vesion để update thêm bảng harvest
SELECT version, description, success
FROM flyway_schema_history
ORDER BY installed_rank DESC;

--Kiểm tra schema hiện tại 
DO $$
BEGIN
    RAISE NOTICE 'Dữ liệu column tồn tại';
END $$;

SELECT column_name, data_type
FROM information_schema.columns
WHERE table_name = 'production_cycles';