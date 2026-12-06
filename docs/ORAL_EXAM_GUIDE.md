# Sözlü Sınav Çalışma Rehberi (PhotoGallery MVP + V2)

Bu rehber, PhotoGallery V2 projesindeki tüm temel ve V2 mühendislik kavramlarını doğrudan **gerçek kaynak dosyaları, sınıflar, metotlar, veritabanı tabloları ve HTTP endpoint'leriyle** ilişkilendirir.

---

## 1. Çekirdek Mimari (MVP Temeli)

- **Giriş noktası ve zamanlayıcı:** `PhotoGalleryApplication.java` (`@SpringBootApplication`, `@EnableScheduling`, `@Bean Clock clock()`). Test edilebilir zaman kontrolü için sabit `LocalDateTime.now()` yerine enjekte edilebilir `Clock` kullanılır.
- **Katmanlı modüler monolit:** Controller (ince HTTP sınırı) → Service (iş kuralları, yetki ve `@Transactional`) → Repository (Spring Data JPA) / `JdbcTemplate` (parametreli SQL ve recursive CTE).
- **DTO vs Entity:** Entity sınıfları (`User`, `Album`, `Photo`) veritabanı satırlarını temsil eder; API sınırında Java `record` DTO'ları (`AuthController.CurrentUser`, `PhotoService.View`, `TrashService.Item`) kullanılarak `passwordHash` veya özel `email` gibi alanların sızması önlenir.
- **JPA + JdbcTemplate birlikte kullanımı:** Basit CRUD ve ilişki gezinmesinde JPA (`AlbumRepository`, `PhotoRepository`, `UserRepository`), composite key ve recursive CTE / toplulaştırma sorgularında (`SocialService`, `FollowCollectionService`, `MapService`, `AnalyticsService`, `AdminService`, `MediaCleanupService`) parametreli `JdbcTemplate` kullanılır.
- **React CSR vs Thymeleaf SSR:** React (`frontend/src/main.jsx`) tarayıcıda çalışır ve `/api/**` JSON uçlarını tüketir; `PortfolioPageController` (`GET /portfolio/{username}`) ise sunucuda `templates/portfolio.html` dosyasını gerçek veritabanı modeliyle HTML'e işler (`th:text` XSS escape yapar).

---

## 2. Güvenlik, RBAC, Matcher Sıralaması ve Oturum Askıya Alma

- **Çözülen problem:** Önceki `SecurityConfig` genel `GET /**` iznine sahipti; kısıtlı V2 uçları bunun altına yazılırsa anonim veya normal kullanıcılar özel/admin uçlarına erişebilirdi.
- **Uygulama:**
  - `config/SecurityConfig.java`:
    1. `.requestMatchers("/api/admin/**").hasRole("ADMIN")`
    2. `.requestMatchers("/api/trash/**", "/api/notifications/**", "/api/collections/**", "/api/analytics/**", "/api/follows/feed").authenticated()`
    3. `.requestMatchers("/api/auth/me", "/api/contacts/**").authenticated()`
    4. Ancak bundan sonra `.requestMatchers(HttpMethod.GET, "/**").permitAll()` tanımlanır.
  - **RBAC (Rol Tabanlı Erişim Kontrolü):** Roller `user_security` tablosunda (`V003__administration.sql`) tutulur. Kayıt (`RegistrationService`) ve profil güncelleme (`UserProfileController`) DTO'ları `role` veya `suspended` alanı kabul etmez (mass assignment ve privilege escalation engeli).
  - **Mevcut oturumun askıya alınması:** `admin/SuspensionFilter.java` (`OncePerRequestFilter`), `AnonymousAuthenticationFilter` sonrasına eklenir. Her istekte `AccountStatusService.suspended(username)` ile güncel DB durumunu kontrol eder; hesap askıdaysa `session.invalidate()`, `SecurityContextHolder.clearContext()` ve `403 Account suspended` döner.
  - **Güvenli Yönetici Bootstrap:** `admin/AdminBootstrapRunner.java` varsayılan olarak hiçbir işlem yapmaz; yalnızca `PHOTOGALLERY_ADMIN_BOOTSTRAP_USERNAME` ortam değişkeni verildiğinde çalışır ve `create` modunda en az 12 karakterli parola zorunlu kılar (hardcoded parola yoktur).
  - **Denetim Kayıtları (Audit Logging):** `AdminService` içindeki tüm askıya alma, fotoğraf/yorum gizleme ve kategori işlemleri `moderation_actions` tablosuna `administrator_id`, `action_type`, `target_type`, `target_id`, zorunlu `reason` ve `created_at` olarak yazılır; parola/özel medya içeriği kaydedilmez.
  - **Gizlilik sınırı:** `AdminService.photos` ve `comments`, `WITH RECURSIVE hidden_albums` CTE'si ile yalnızca herkese açık albüm ağaçlarındaki içerikleri listeler; yöneticiler bile özel albüm içeriklerini göremez.
  - **Doğrulama:** `SecurityBoundaryTest`, `AdminServiceTest`, `SuspensionFilterTest`, `AdminBootstrapRunnerTest` ve canlı MySQL'de aktif oturumlu kullanıcının anında 403 alması test edildi.

---

## 3. Veri Yaşam Döngüsü: Soft Deletion, Effective Deletion, Geri Yükleme ve 10 Günlük Kalıcı Temizlik

- **Soft deletion vs Effective deletion:**
  - `albums.deleted_at` **doğrudan** silinmeyi, `albums.effective_deleted` ise doğrudan veya bir ata albümden **kalıtılan** silinmeyi ifade eder.
  - `AlbumService.delete(..., "recursive")` yalnızca kök silinen albüme `deleted_at` atar; alt albümlerde yalnızca `effective_deleted = true` yapar. Böylece daha önce bağımsız silinmiş bir alt albümün `deleted_at` zaman damgası ezilmez!
- **Geri Yükleme (Trash & Restore):**
  - `TrashController` (`/api/trash`, `/api/trash/albums/{id}/restore`, `/api/trash/photos/{id}/restore`, `/api/trash/photos/{id}/image`) ve `TrashService`:
  - `TrashService.list` her öğe için `expectedPermanentDeletionAt` (`deletedAt + 10 gün`) ve `daysRemaining` hesaplar; `GET /api/trash/photos/{id}/image` yalnızca fotoğraf sahibine silinmiş önizleme sunar.
  - `restoreAlbum` yalnızca üst albüm aktifse çalışır (`409` aksi hâlde) ve `refreshTree` ile bağımsız silinmiş (`deleted_at IS NOT NULL`) alt albümleri silinmiş durumda tutar.
  - `restorePhoto`, orijinal albüm silinmişse kullanıcının seçtiği aktif bir hedef albüme (`destinationAlbumId`) kurtarma sağlar.
- **Zamanlanmış Görevler, İdempotensi, Kalıcı İşler ve Dağıtık Tutarlılık (MySQL + Cloudinary):**
  - **Problem:** MySQL transaction'ı Cloudinary HTTP çağrısını geri alamaz; iki sunucu örneği aynı fotoğrafı eşzamanlı silebilir veya kullanıcı geri yüklerken temizlik işi Cloudinary dosyasını yok edebilir.
  - **Çözüm:** `V001__cleanup_jobs.sql` (`media_cleanup_jobs`), `cleanup/CleanupPolicy.java`, `cleanup/MediaCleanupService.java`, `cleanup/CleanupScheduler.java`:
    - Durum makinesi: `PENDING → IN_PROGRESS → COMPLETED / RETRY / FAILED / CANCELLED`.
    - **Eşzamanlılık güvenliği:** `claimNextJob()` kısa bir transaction içinde `SELECT ... FOR UPDATE SKIP LOCKED` ile işi `IN_PROGRESS` olarak sahiplenir.
    - **Geri yükleme-temizlik yarış koruması:** `TrashService` geri yükleme sırasında `media_cleanup_jobs` satırını `FOR UPDATE` ile kilitler; `PENDING` ise `CANCELLED` yapar, `IN_PROGRESS`/`RETRY`/`COMPLETED` ise `409 Conflict` ile geri yüklemeyi reddeder.
    - **İdempotensi ve yeniden deneme:** Cloudinary `destroyWithResult` yalnızca `"ok"` veya `"not found"` döndürürse DB satırı silinip iş `COMPLETED` olur. Cloudinary yapılandırılmamışsa (`503`) veya ağ hatası olursa DB satırı **korunur** ve iş üstel geri çekilmeyle (`5dk, 10dk, 20dk...`) `RETRY` olur.
    - **Çökme sonrası kurtarma:** `recoverStaleClaims()`, `staleClaimMinutes` (15 dk) süresini aşan `IN_PROGRESS` işleri `RETRY` durumuna döndürür.
    - **Boş albüm temizliği:** `purgeExpiredEmptyAlbums()`, fotoğrafı kalmamış ve süresi dolmuş master olmayan albümleri yapraktan köke (`bottom-up`) siler.
  - **Doğrulama:** `CleanupPolicyTest`, `MediaCleanupServiceTest`, `TrashServiceTest`, `AlbumServiceTest` ve canlı MySQL üzerinde 11 günlük silinmiş fotoğrafın Cloudinary yokken `RETRY` durumuna geçip DB'de korunduğu doğrulandı.

---

## 4. Multipart Yükleme, Çoklu/Sürükle-Bırak Kuyruk ve EXIF Gizliliği

- **Multipart istekler ve sıralı kuyruk:**
  - `frontend/src/uploadQueue.js` ve `frontend/src/BatchUpload.jsx`: Her dosya bağımsız `multipart/form-data` isteği (`POST /api/photos`) ile **sıralı** (`peak concurrency = 1`) yüklenir. Bu sayede kısmi başarıda başarılı dosyalar tekrar gönderilmeden yalnızca hatalı öğeler yeniden denenebilir ve sunucu kaynak tüketimi sınırlanır (en fazla 20 dosya, 10 MB/dosya).
  - DB kaydı hata verirse `PhotoService.create` önce anlık `cloud.delete(publicId)` dener; o da başarısız olursa `MediaCleanupService.enqueueOrphanAsset` ile kalıcı yetim temizlik işi oluşturur.
  - `BatchUpload.jsx` klavye erişilebilir drop-zone (`Enter`/`Space`) ve `URL.revokeObjectURL` bellek temizliği içerir.
- **EXIF Çıkarımı ve Metadata Gizliliği:**
  - `media/ExifExtractionService.java` (`com.drewnoakes:metadata-extractor`) ve `V005__exif_and_map.sql` (`photo_exif` tablosu).
  - Yalnızca güvenli fotoğrafçılık alanları (`cameraMake`, `cameraModel`, `lensModel`, `capturedAt`, `iso`, `aperture`, `exposureTime`, `focalLength`, `imageWidth`, `imageHeight`, `orientation`) saklanır; seri numaraları asla okunmaz/saklanmaz.
  - Gömülü GPS koordinatları (`gps_latitude`, `gps_longitude`) **varsayılan olarak gizlidir**; yalnızca fotoğraf sahibine düzenleme ekranında öneri (`exifGpsSuggestion`) olarak verilir ve asla otomatik harita işaretçisine dönüştürülmez.
  - `CloudinaryService.transform` teslim sırasında `.angle("exif").flags("strip_profile")` uygular.
  - **Doğrulama:** `ExifExtractionServiceTest` gerçek JPEG+EXIF+GPS+Orientation(6), EXIF'siz PNG ve bozuk bayt dizileriyle test edildi.

---

## 5. Tema Sistemi (React State + CSS Variables)

- `frontend/index.html` içindeki erken inline script, React yüklenmeden önce `localStorage['photogallery-theme']` ve `prefers-color-scheme` değerini okuyarak `document.documentElement.dataset.theme` ayarlar (FOUC engeli).
- `frontend/src/theme.js` (`resolveTheme`) ve `frontend/src/style.css` (`:root` ve `:root[data-theme="dark"]` CSS değişkenleri) tüm bileşenleri tek CSS katmanında temalar; `templates/portfolio.html` de aynı `localStorage` anahtarını okuyarak Thymeleaf sayfasında görsel tutarlılık sağlar.

---

## 6. Sosyal İlişkiler: Self-Referential Follows, Kalıcı Bildirimler ve Çoktan-Çoğa Koleksiyonlar

- **Follow Sistemi (`V002__social.sql`, `v2social/FollowCollectionService.java`):**
  - `follows(follower_id, followed_id)` self-referential çoktan-çoğa tablodur; `PRIMARY KEY (follower_id, followed_id)` tekrarı, `CHECK (follower_id <> followed_id)` kendi kendini takibi veritabanı düzeyinde engeller.
  - Takip etmek gizli albüm yetkisi vermez: `followingFeed` (`GET /api/follows/feed`), `hidden_albums` CTE'si, `deleted_at IS NULL`, `moderation_hidden = 0` ve `suspended = 0` filtrelerini uygular.
- **Kalıcı Bildirimler ve Polling (`V004__notifications.sql`, `v2notifications/NotificationWriter.java`, `NotificationService.java`, `NotificationController.java`):**
  - `FOLLOW`, `LIKE`, `COMMENT`, `CONTACT_REQUEST`, `CONTACT_ACCEPTED`, `CONTACT_REJECTED` olayları ilgili işlemin transaction'ı içinde `INSERT ... ON DUPLICATE KEY UPDATE` ile idempotent kaydedilir; `CHECK (recipient_id <> actor_id)` öz-bildirimi engeller.
  - React (`main.jsx`) WebSocket karmaşıklığı olmadan rota değişiminde ve 30 saniyelik polling ile `/api/notifications/unread-count` günceller.
  - Okuma sırasında `NotificationService.sanitize`, hedef fotoğraf/yorumun güncel görünürlüğünü `SocialService.requireVisiblePhoto` ile tekrar denetler; silinmiş veya gizlenmiş hedefin ID/URL bilgisini sızdırmaz.
- **Koleksiyonlar vs Albümler vs Beğeniler (`collections`, `collection_photos`):**
  - **Albüm:** Fotoğrafın sahibine ait hiyerarşik sahiplik/gizlilik kapsayıcısıdır.
  - **Koleksiyon:** Kullanıcının kendi veya başkalarının görünür fotoğraflarını **referans** olarak grupladığı varsayılan özel listedir (`collection_photos` many-to-many). Koleksiyondan fotoğraf çıkarmak orijinal fotoğrafı veya Cloudinary asset'ini silmez; fotoğraf sonradan gizlenir veya silinirse okuma anında otomatik filtrelenir.
  - **Beğeni:** Tekil etkileşim sayacıdır.

---

## 7. Coğrafi Koordinatlar, Harita Keşfi ve SQL Toplulaştırma (Analitik)

- **Harita Keşfi (`V005__exif_and_map.sql`, `map/MapService.java`, `ExploreMapPage.jsx`, `LocationPicker.jsx`):**
  - `photos.latitude DECIMAL(9,6)`, `longitude DECIMAL(9,6)`, `location_published BOOLEAN` ve DB `CHECK` kısıtları (`-90..90`, `-180..180`, koordinatsız yayınlama engeli).
  - Leaflet + OpenStreetMap standart karoları (`© OpenStreetMap contributors`); yüksek trafikli üretimde özel karo sağlayıcısı gerekir.
  - `spreadOverlappingMarkers` aynı noktadaki birden fazla fotoğrafı küçük bir spiral ile ayırarak her birinin tıklanabilmesini sağlar.
- **Profil Analitiği (`V006__analytics_views.sql`, `analytics/AnalyticsService.java`, `AnalyticsPage.jsx`):**
  - Tüm sayımlar tekil toplulaştırma (SQL `COUNT`, `GROUP BY DATE(created_at)`) sorgularıyla yapılır — N+1 sorgu yoktur ve tüm veri belleğe yüklenmez.
  - `GET /api/users/{username}/stats` yalnızca public aktif verileri, `GET /api/analytics/me` ise sahibin özel albümleri dâhil tüm aktif verilerini döndürür.
  - `photo_views(photo_id, viewer_key, view_date)` composite PK'sı ile aynı kullanıcı veya SHA-256 oturum özeti günde en fazla bir kez sayılır; IP adresi saklanmaz.

---

## 8. Şema Migration ve Sürüm Güvenliği

- `database/schema.sql` `DROP TABLE` içerdiği için yalnızca sıfır izole veritabanında kullanılır; mevcut veritabanı evrimi için `database/migrations/V001..V006` versiyonlu, veri koruyan SQL migration dosyaları yazılmıştır.
- `spring.jpa.hibernate.ddl-auto=none` korunarak Hibernate'in üretim verisini değiştirmesi engellenir.

---

## 9. Bilinen Sınırlar (Sınavda Dürüstçe Belirtilecek Noktalar)

1. **Canlı Cloudinary doğrulaması:** Ortamda `CLOUDINARY_*` kimlik bilgileri bulunmadığı için canlı yükleme, dönüşümlü teslim ve gerçek uzak silme henüz canlı hesapla test edilmedi (kod ve mock/retry testleri tamamlandı).
2. **Bulut deployment:** Üretim URL'si henüz yayınlanmadı; tek JAR + MySQL + environment yapılandırması hazırdır.
3. **OpenStreetMap karo politikası:** Geliştirme ve akademik demo için uygundur; büyük ölçekli üretim trafiği için özel karo sağlayıcısı gerekir.
4. **`PhotoService.list` bellek içi filtreleme:** Mevcut MVP arama akışı korundu; çok büyük fotoğraf kataloglarında SQL tam metin/pagination'a taşınması sonraki iyileştirme adımıdır.
