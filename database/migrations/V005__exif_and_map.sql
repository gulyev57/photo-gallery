-- Apply only after earlier migrations to an explicitly selected PhotoGallery database.
-- Stores whitelisted photographic EXIF metadata (GPS remains private by default)
-- and explicit user-consented public map coordinates on photos.

CREATE TABLE photo_exif (
  photo_id BIGINT NOT NULL,
  camera_make VARCHAR(100) DEFAULT NULL,
  camera_model VARCHAR(120) DEFAULT NULL,
  lens_model VARCHAR(150) DEFAULT NULL,
  captured_at DATETIME DEFAULT NULL,
  iso INT DEFAULT NULL,
  aperture VARCHAR(32) DEFAULT NULL,
  exposure_time VARCHAR(32) DEFAULT NULL,
  focal_length VARCHAR(32) DEFAULT NULL,
  image_width INT DEFAULT NULL,
  image_height INT DEFAULT NULL,
  orientation TINYINT DEFAULT NULL,
  gps_latitude DECIMAL(9,6) DEFAULT NULL,
  gps_longitude DECIMAL(9,6) DEFAULT NULL,
  PRIMARY KEY (photo_id),
  CONSTRAINT fk_photo_exif_photo FOREIGN KEY (photo_id) REFERENCES photos(id) ON DELETE CASCADE,
  CONSTRAINT chk_photo_exif_orientation CHECK (orientation IS NULL OR (orientation BETWEEN 1 AND 8)),
  CONSTRAINT chk_photo_exif_gps_lat CHECK (gps_latitude IS NULL OR (gps_latitude BETWEEN -90.000000 AND 90.000000)),
  CONSTRAINT chk_photo_exif_gps_lng CHECK (gps_longitude IS NULL OR (gps_longitude BETWEEN -180.000000 AND 180.000000))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE photos
  ADD COLUMN latitude DECIMAL(9,6) DEFAULT NULL,
  ADD COLUMN longitude DECIMAL(9,6) DEFAULT NULL,
  ADD COLUMN location_published BOOLEAN NOT NULL DEFAULT FALSE,
  ADD CONSTRAINT chk_photos_lat CHECK (latitude IS NULL OR (latitude BETWEEN -90.000000 AND 90.000000)),
  ADD CONSTRAINT chk_photos_lng CHECK (longitude IS NULL OR (longitude BETWEEN -180.000000 AND 180.000000)),
  ADD CONSTRAINT chk_photos_coords_pair CHECK ((latitude IS NULL AND longitude IS NULL) OR (latitude IS NOT NULL AND longitude IS NOT NULL)),
  ADD CONSTRAINT chk_photos_location_pub CHECK (location_published = 0 OR (latitude IS NOT NULL AND longitude IS NOT NULL));

CREATE INDEX idx_photos_map_pub ON photos (location_published, deleted_at, moderation_hidden, latitude, longitude);
