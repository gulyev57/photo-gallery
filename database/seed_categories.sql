-- Safe to re-run; category names remain unique under the database collation.
INSERT INTO categories (name) VALUES
  ('Portrait'), ('Landscape'), ('Street'), ('Nature'), ('Architecture')
ON DUPLICATE KEY UPDATE name = VALUES(name);
