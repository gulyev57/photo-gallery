# PhotoGallery V2 Database Migrations

Apply these migrations strictly in numerical order to an explicitly selected database **after** the MVP schema (`database/schema.sql` — never apply `schema.sql` to a database that already holds user data because it contains `DROP TABLE` statements).

## Ordered Migration List

1. `V001__cleanup_jobs.sql` — Adds `media_cleanup_jobs` for persistent, crash-recoverable 10-day media purging and failed upload compensation.
2. `V002__social.sql` — Adds `follows`, `collections`, and `collection_photos`.
3. `V003__administration.sql` — Adds `user_security`, `moderation_actions`, and `moderation_hidden` columns on `photos` and `comments`.
4. `V004__notifications.sql` — Adds `notifications` with recipient/read indexes and self-notification guard.
5. `V005__exif_and_map.sql` — Adds `photo_exif` (private GPS by default) and explicit map publication columns (`latitude`, `longitude`, `location_published`) with coordinate check constraints on `photos`.
6. `V006__analytics_views.sql` — Adds `photo_views` for daily deduplicated view tracking without IP storage.

## Safe Application Example (Isolated Database)

```bash
for f in database/migrations/V00*.sql; do
  echo "Applying $f"
  mysql -u "$DB_USER" -p "$DB_NAME" < "$f"
done
```
