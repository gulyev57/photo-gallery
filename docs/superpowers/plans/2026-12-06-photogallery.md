# PhotoGallery Implementation Plan

**Goal:** Deliver the requested database-backed portfolio with secure authentication, album privacy, image upload, social features, React, and Thymeleaf.

**Architecture:** A Spring Boot modular monolith uses MySQL, session authentication and CSRF protection. React consumes same-origin REST APIs; Thymeleaf renders public portfolios. Cloudinary stores authenticated assets.

**Milestones:**
1. Map the existing schema and establish safe configuration, registration, session security and atomic master-album creation; test and commit.
2. Implement hierarchical albums and photos with ownership, privacy and soft deletion; integrate Cloudinary with compensation; test and commit.
3. Integrate social interactions and search, then React and Thymeleaf; test and commit coherent milestones.
4. Verify isolated MySQL-backed workflows and frontend build, document actual behavior, prepare deployment and a clean submission archive.

**Constraints:** Never execute the destructive dump on an existing database; never disclose credentials. Private ancestor visibility and resource ownership apply to every access path. Report external-service and deployment blockers honestly.
