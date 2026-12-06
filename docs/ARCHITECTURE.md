# Mimari ve Veri Modeli (PhotoGallery V2)

PhotoGallery V2, mevcut **modüler monolit** Spring Boot + MySQL + React + Thymeleaf mimarisini koruyarak 12 yeni özelliği açık sınırlar, ilişkisel kısıtlar ve sunucu tarafı yetki kurallarıyla entegre eder.

## Veritabanı Şeması (18 Tablo)

- **MVP çekirdek tabloları (9):** `users`, `albums`, `photos`, `categories`, `tags`, `photo_tags`, `likes`, `comments`, `contact_requests`.
- **V2 migration tabloları (9):** `media_cleanup_jobs` (`V001`), `follows`, `collections`, `collection_photos` (`V002`), `user_security`, `moderation_actions` (`V003`), `notifications` (`V004`), `photo_exif` (`V005`), `photo_views` (`V006`).
- **Ek sütunlar:** `photos.moderation_hidden`, `comments.moderation_hidden` (`V003`); `photos.latitude`, `photos.longitude`, `photos.location_published` (`V005`).

```mermaid
erDiagram
    users ||--o{ albums : owns
    albums o|--o{ albums : parent_of
    albums ||--o{ photos : contains
    categories o|--o{ photos : categorizes
    photos ||--o{ photo_tags : has
    tags ||--o{ photo_tags : labels
    users ||--o{ likes : makes
    photos ||--o{ likes : receives
    users ||--o{ comments : writes
    photos ||--o{ comments : receives
    users ||--o{ contact_requests : sends
    users ||--o{ contact_requests : receives
    photos ||--o| photo_exif : has_exif
    photos ||--o{ photo_views : viewed_in
    photos o|--o| media_cleanup_jobs : cleanup_job
    users ||--o{ follows : follows
    users ||--o{ collections : curates
    collections ||--o{ collection_photos : references
    photos ||--o{ collection_photos : saved_in
    users ||--o{ notifications : receives
    users ||--o| user_security : role_and_status
    users ||--o{ moderation_actions : audits
```

## Uygulama Mimarisi

```mermaid
flowchart LR
    Browser[Tarayıcı] --> SPA["React 18 / Vite / Leaflet SPA"]
    Browser --> SSR["Thymeleaf SSR (/portfolio/{username})"]
    SPA --> Sec["Spring Security + CSRF + SuspensionFilter"]
    SSR --> Sec
    Sec --> Ctrl["REST & MVC Controllers"]
    Ctrl --> Svc["Domain Services (Album, Photo, Trash, Cleanup, Exif, Social, Notifications, Map, Analytics, Admin)"]
    Svc --> JPA["Spring Data JPA"]
    Svc --> JDBC["Parameterized JdbcTemplate + Recursive CTE"]
    JPA --> DB[(MySQL 8.4)]
    JDBC --> DB
    Svc --> Cloud["Cloudinary Authenticated API"]
    Sched["@Scheduled CleanupScheduler"] --> Svc
```

## Kritik Mimari Kararlar

### 1. Doğrudan Silme vs Kalıtılan (Effective) Silme
- `AlbumService.delete(..., "recursive")` yalnızca kök silinen albümün `deleted_at` zaman damgasını yazar; alt albümlerde yalnızca `effective_deleted = true` işaretler ve önceden bağımsız silinmiş alt kaynakların `deleted_at` değerini **ezmez**.
- `TrashService.restoreAlbum` geri yükleme sırasında ağaçta yalnızca `deleted_at IS NULL` olan alt düğümlerin `effective_deleted` bayrağını temizler; bağımsız silinmiş alt albüm ve fotoğraflar çöp kutusunda kalır.

### 2. MySQL – Cloudinary Dağıtık Tutarlılığı ve Kalıcı Temizlik
- MySQL transaction'ı dış HTTP çağrısını (Cloudinary `destroy`) atomik olarak kapsayamaz.
- `MediaCleanupService`, `media_cleanup_jobs` üzerinde kalıcı durum makinesi yürütür:
  1. Süresi dolan (varsayılan 10 gün) fotoğraflar `PENDING` olarak kuyruğa alınır.
  2. İşçi, kısa bir transaction içinde `SELECT ... FOR UPDATE SKIP LOCKED` ile işi `IN_PROGRESS` olarak sahiplenir ve commit eder.
  3. Bu aşamadan sonra `TrashService` geri yüklemeyi `409 Conflict` ile reddeder (geri yükleme-temizlik yarış koruması).
  4. DB transaction'ı dışında `CloudinaryService.destroyWithResult` çağrılır; yalnızca `"ok"` veya `"not found"` yanıtında `photos` satırı kalıcı olarak silinip iş `COMPLETED` yapılır.
  5. Kimlik bilgileri eksik veya ağ hatası varsa iş üstel geri çekilmeyle `RETRY` (veya `maxAttempts` sonrası `FAILED`) olur; DB kaydı silinmez.
  6. Çökme sonrası `IN_PROGRESS` kalan işler `recoverStaleClaims()` ile otomatik kurtarılır.
  7. Yeni yüklemede DB kaydı başarısız olup anlık Cloudinary telafisi de hata verirse `enqueueOrphanAsset` ile kalıcı yetim temizlik işi açılır.

### 3. Güvenlik, Matcher Sıralaması ve Oturum Askıya Alma
- `SecurityConfig`, kısıtlı kuralları (`/api/admin/**` → `ADMIN`; `/api/trash/**`, `/api/notifications/**`, `/api/collections/**`, `/api/analytics/**`, `/api/follows/feed`, `/api/auth/me`, `/api/contacts/**` → `authenticated()`) genel `GET /**` izninden **önce** tanımlar.
- `AccountStatusService`, `user_security` tablosundan güncel rol ve askı durumunu okur.
- `SuspensionFilter`, `AnonymousAuthenticationFilter` sonrasına yerleştirilir: askıya alınan kullanıcının mevcut oturumu bir sonraki ilk istekte geçersiz kılınır ve `403 Account suspended` döner.

### 4. EXIF Gizliliği, Harita Onayı ve Analitik Ayrımı
- `ExifExtractionService`, yalnızca beyaz listedeki fotoğrafçılık alanlarını çıkarır (seri numarası/kişisel cihaz kimliği saklanmaz). Gömülü GPS verisi yalnızca `photo_exif.gps_latitude/longitude` alanlarında tutulur ve yalnız fotoğraf sahibine düzenleme ekranında öneri olarak sunulur.
- `CloudinaryService.transform`, teslim edilen görsellerde `angle("exif")` ve `flags("strip_profile")` uygular.
- Harita keşfi (`MapService`) yalnızca `location_published = 1`, silinmemiş, moderasyonda gizlenmemiş, askıya alınmamış sahibe ait ve gizli atası olmayan (`WITH RECURSIVE hidden_albums`) fotoğrafları döndürür.
- `AnalyticsService`, herkese açık istatistikler (`hidden_albums` dışlar) ile sahip-özel analitiği (`deleted_albums` dışlar, özel albümleri sahibe gösterir) kesin biçimde ayırır. `photo_views` IP adresi saklamaz; kullanıcı ID veya SHA-256 oturum özetiyle günde bir kez sayım yapar.
