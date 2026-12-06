-- Apply only after the MVP schema, to an explicitly selected database.
-- Persistent cleanup job queue for expired soft-deleted media and failed upload compensations.
CREATE TABLE media_cleanup_jobs (
  id BIGINT NOT NULL AUTO_INCREMENT,
  photo_id BIGINT DEFAULT NULL,
  cloudinary_public_id VARCHAR(255) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  attempt_count INT NOT NULL DEFAULT 0,
  next_attempt_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  claimed_by VARCHAR(100) DEFAULT NULL,
  claimed_at DATETIME DEFAULT NULL,
  last_error VARCHAR(500) DEFAULT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_cleanup_public_id (cloudinary_public_id),
  KEY idx_cleanup_status_next (status, next_attempt_at, id),
  KEY idx_cleanup_photo (photo_id),
  CONSTRAINT fk_cleanup_photo FOREIGN KEY (photo_id) REFERENCES photos(id) ON DELETE SET NULL,
  CONSTRAINT chk_cleanup_status CHECK (status IN ('PENDING','IN_PROGRESS','RETRY','COMPLETED','FAILED','CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
