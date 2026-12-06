-- Apply only after earlier migrations to an explicitly selected PhotoGallery database.
-- Lightweight daily deduplicated photo views without storing IP addresses or personal identifiers.
CREATE TABLE photo_views (
  photo_id BIGINT NOT NULL,
  viewer_key VARCHAR(64) NOT NULL,
  view_date DATE NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (photo_id, viewer_key, view_date),
  KEY idx_photo_views_date (view_date, photo_id),
  CONSTRAINT fk_photo_views_photo FOREIGN KEY (photo_id) REFERENCES photos(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
