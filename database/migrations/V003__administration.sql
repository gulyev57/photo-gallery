-- Apply explicitly to the selected PhotoGallery database after earlier migrations.
-- Existing users default to USER and active when no row exists. No administrator is created.
CREATE TABLE user_security (
  user_id BIGINT NOT NULL PRIMARY KEY,
  role VARCHAR(10) NOT NULL DEFAULT 'USER',
  suspended BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT fk_user_security_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  CONSTRAINT chk_user_security_role CHECK (role IN ('USER','ADMIN'))
) ENGINE=InnoDB;

CREATE TABLE moderation_actions (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  administrator_id BIGINT NOT NULL,
  action_type VARCHAR(40) NOT NULL,
  target_type VARCHAR(20) NOT NULL,
  target_id BIGINT NOT NULL,
  reason VARCHAR(500) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_moderation_created (created_at, id),
  CONSTRAINT fk_moderation_administrator FOREIGN KEY (administrator_id) REFERENCES users(id)
) ENGINE=InnoDB;

ALTER TABLE photos ADD COLUMN moderation_hidden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE comments ADD COLUMN moderation_hidden BOOLEAN NOT NULL DEFAULT FALSE;
