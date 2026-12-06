# PhotoGallery V2 Implementation Plan

**Goal:** Extend the preserved MVP on `feature/photogallery-v2` with the twelve requested features and verified privacy boundaries.

**Architecture:** Retain the Spring Boot monolith, MySQL, session/CSRF authentication, React and Thymeleaf. Apply explicit ordered SQL migrations only to isolated test databases; never auto-apply the legacy destructive dump to existing data.

**Phases:**

1. Reproduce and fix recursive deletion timestamp loss and security matcher ordering. Model direct deletion separately from inherited hiding, add owner-only restore and persistent, concurrency-safe cleanup with an explicit Cloudinary failure policy.
2. Add bounded multi-image uploads, accessible drag-and-drop, EXIF extraction with private GPS and metadata-safe image delivery.
3. Add follows, persistent notifications and private collections. Recheck current image visibility for every collection or notification target.
4. Add explicitly published map locations and aggregate statistics; exclude private and deleted content from public results.
5. Add server-enforced administration, suspension of existing sessions, audit records and documented non-default bootstrap.
6. Integrate all React views, persistent theme, tests, migrations, documentation and a separately named V2 submission candidate.

**Critical checks:** Independent deletion must survive ancestor restore; cleanup and restore must not race; failed remote deletion must remain retryable; ordinary users cannot reach admin endpoints; follow and collection membership never bypass album privacy; GPS is never published implicitly.

**Operational constraints:** Keep `main` and the existing MVP ZIP unchanged. Do not use human databases or real media for destructive tests. Report Cloudinary and deployment blockers without claiming live verification.
