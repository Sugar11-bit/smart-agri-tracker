ALTER TABLE farming_log_photos
    ADD COLUMN cloud_public_id VARCHAR(500),
ADD COLUMN cloud_url TEXT;

CREATE UNIQUE INDEX uq_photo_cloud_public_id
    ON farming_log_photos(cloud_public_id)
    WHERE cloud_public_id IS NOT NULL;