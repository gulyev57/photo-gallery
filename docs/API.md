# HTTP API Referansı (MVP + V2)

Tüm state-changing istekler (`POST`, `PUT`, `PATCH`, `DELETE`) aynı origin oturum çereziyle birlikte `GET /api/csrf` üzerinden alınan CSRF token header'ını gerektirir.

## 1. Kimlik Doğrulama ve Profil

| Metot ve Yol | Yetki | Açıklama |
| --- | --- | --- |
| `GET /api/csrf` | Herkese açık | `{token, headerName}` döner. |
| `POST /api/auth/register` | Herkese açık | Kullanıcı + master albüm oluşturur (201). Rol her zaman `USER`. |
| `POST /api/auth/login` | Herkese açık | Oturum açar; `{id, username, email, bio, profileImageUrl, role}`. Askıdaki hesap 403. |
| `GET /api/auth/me` | Oturum | Güncel oturum kullanıcısı ve rolü (`USER` / `ADMIN`). |
| `POST /api/auth/logout` | Oturum | Oturumu kapatır (204). |
| `GET /api/users` | Herkese açık | Herkese açık fotoğrafçı listesi (e-posta içermez). |
| `GET /api/users/{username}` | Herkese açık | Herkese açık profil DTO'su. |
| `PUT /api/users/me` | Oturum | Profili günceller (username değişirse oturum yenilenir). |
| `GET /portfolio/{username}` | Herkese açık | **Thymeleaf SSR** portfolyo HTML sayfası (yalnız public albümler). |

## 2. Albümler ve Fotoğraflar (EXIF + Konum Dahil)

| Metot ve Yol | Yetki | Açıklama |
| --- | --- | --- |
| `GET /api/albums?username=&parentId=` | Görünürlük | Görünür albüm listesi. |
| `GET /api/albums/{id}` | Görünürlük | Albüm detayı. |
| `POST /api/albums` | Oturum | Yeni albüm oluşturur (201). |
| `PUT /api/albums/{id}` | Sahip | Albüm güncelleme (döngü ve master taşıma korumalı). |
| `DELETE /api/albums/{id}?mode=move\|recursive` | Sahip | Soft delete; `recursive` bağımsız silinmiş alt zaman damgalarını korur. |
| `GET /api/photos?search=&category=&tag=&albumId=&page=0&size=20` | Görünürlük | Filtreli ve sayfalı galeri. |
| `GET /api/photos/{id}` | Görünürlük | Fotoğraf detayı + `exif` + yayınlı koordinatlar (sahibe ayrıca `exifGpsSuggestion`). |
| `POST /api/photos` | Oturum + Sahip | Multipart yükleme (`file`, `title`, `albumId`, opsiyonel `description`, `location`, `categoryId`, `tags`, `latitude`, `longitude`, `locationPublished`). EXIF çıkarımı yapar. |
| `PUT /api/photos/{id}` | Sahip | Metadata, koordinat ve `locationPublished` güncelleme. |
| `DELETE /api/photos/{id}` | Sahip | Fotoğrafı çöp kutusuna taşır (204). |
| `GET /api/photos/{id}/image?size=full\|thumb` | Görünürlük | İmzalı Cloudinary teslimi (profil/EXIF soyulmuş ve yönelim düzeltilmiş). |

## 3. Çöp Kutusu ve Geri Yükleme (Feature 1 & 2)

| Metot ve Yol | Yetki | Açıklama |
| --- | --- | --- |
| `GET /api/trash` | Oturum (Sahip) | Silinen albümler ve fotoğraflar (`deletedAt`, `expectedPermanentDeletionAt`, `daysRemaining`, `purgeLocked`, `retentionDays`). |
| `POST /api/trash/albums/{id}/restore` | Sahip | Silinen albümü geri yükler; üst albüm silinmişse veya temizlik başlamışsa 409. |
| `POST /api/trash/photos/{id}/restore?destinationAlbumId=` | Sahip | Silinen fotoğrafı orijinal veya seçili aktif albüme geri yükler; temizlik başlamışsa 409. |
| `GET /api/trash/photos/{id}/image?size=thumb\|full` | Sahip | Çöp kutusundaki fotoğraf için sahip-özel korumalı önizleme. |

## 4. Sosyal, Takip, Bildirimler ve Koleksiyonlar (Feature 7, 8, 9)

| Metot ve Yol | Yetki | Açıklama |
| --- | --- | --- |
| `POST /api/photos/{id}/like` / `DELETE .../like` | Oturum | Beğen / beğeniyi kaldır (beğenide bildirim üretir). |
| `GET /api/photos/{id}/comments` / `POST` / `PUT /api/comments/{id}` / `DELETE` | Görünürlük / Sahip | Moderasyonda gizlenmemiş yorumlar; yeni yorumda bildirim. |
| `GET /api/contacts/incoming\|outgoing` / `POST /api/contacts` / `PATCH /api/contacts/{id}` | Oturum | İletişim istekleri; gönderim/kabul/red bildirim üretir. |
| `GET /api/follows/{username}` | Herkese açık | `{followers, following, followed}`. |
| `GET /api/follows/{username}/followers\|following?page=0` | Herkese açık | Sayfalı takipçi / takip edilen listesi. |
| `POST /api/follows/{username}` / `DELETE` | Oturum | Takip et (400 self, 409 duplicate) / takipten çık. |
| `GET /api/follows/feed?page=0&size=20` | Oturum | Takip edilen aktif kullanıcıların herkese açık fotoğrafları. |
| `GET /api/notifications?page=0` | Oturum | Sayfalı bildirimler (erişilemeyen hedeflerin ID/URL'i gizlenir). |
| `GET /api/notifications/unread-count` | Oturum | `{unread}`. |
| `POST /api/notifications/{id}/read` | Sahip | Tekil bildirimi okundu işaretle (204). |
| `POST /api/notifications/read-all` | Oturum | Tüm bildirimleri okundu işaretle (204). |
| `GET /api/collections` / `POST /api/collections` | Oturum | Özel koleksiyonları listele / oluştur. |
| `POST /api/collections/favorites` | Oturum | Varsayılan `Favorites` koleksiyonunu al/oluştur. |
| `PUT /api/collections/{id}` / `DELETE /api/collections/{id}` | Sahip | Koleksiyonu yeniden adlandır / sil (orijinal fotoğraflar silinmez). |
| `GET /api/collections/{id}/photos?page=0` | Sahip | Koleksiyondaki hâlen görünür fotoğraf ID'leri. |
| `GET /api/collections/{id}/items?page=0` | Sahip | Koleksiyondaki hâlen görünür fotoğrafların özet DTO'ları. |
| `GET /api/collections/photo/{photoId}` | Oturum | Fotoğrafın kayıtlı olduğu kullanıcı koleksiyon ID'leri. |
| `POST /api/collections/{id}/photos/{photoId}` / `DELETE` | Sahip | Koleksiyona fotoğraf ekle (409 duplicate) / çıkar. |

## 5. Harita Keşfi ve Profil Analitiği (Feature 10 & 11)

| Metot ve Yol | Yetki | Açıklama |
| --- | --- | --- |
| `GET /api/map/photos?minLat=&maxLat=&minLng=&maxLng=&category=&tag=&limit=200` | Herkese açık | Sınırlı harita işaretçileri (yalnızca `location_published=1` ve public aktif fotoğraflar). |
| `POST /api/photos/{id}/view` | Görünürlük | Günlük tekilleştirilmiş görüntülenme kaydı (204, IP saklamaz). |
| `GET /api/users/{username}/stats` | Herkese açık | Herkese açık profil istatistikleri (özel/silinmiş veriyi sızdırmaz). |
| `GET /api/analytics/me` | Oturum (Sahip) | Sahip-özel analitik (açık/özel kırılımı, en çok beğenilen 5 fotoğraf, son 30 günlük aktivite). |

## 6. Yönetim ve Moderasyon (Feature 12 — Yalnız `ROLE_ADMIN`)

| Metot ve Yol | Yetki | Açıklama |
| --- | --- | --- |
| `GET /api/admin/dashboard` | `ADMIN` | Platform geneli özet istatistikler. |
| `GET /api/admin/users?q=&page=0&size=25` | `ADMIN` | Kullanıcı arama ve rol/askı durumu listeleme. |
| `GET /api/admin/photos?q=&page=0&size=25` | `ADMIN` | Yalnızca herkese açık fotoğrafların moderasyon listesi (özel albümler açılmaz). |
| `GET /api/admin/comments?page=0&size=25` | `ADMIN` | Herkese açık fotoğraflardaki yorumların moderasyon listesi. |
| `GET /api/admin/audit?page=0&size=25` | `ADMIN` | Denetim kayıtları (`moderation_actions`). |
| `PATCH /api/admin/users/{id}/suspension` | `ADMIN` | `{suspended, reason}`; askıya alınca mevcut oturum anında reddedilir. |
| `PATCH /api/admin/photos/{id}/moderation` | `ADMIN` | `{hidden, reason}`; fotoğrafı herkese açık görünümden geri alınabilir şekilde gizler. |
| `PATCH /api/admin/comments/{id}/moderation` | `ADMIN` | `{hidden, reason}`; yorumu geri alınabilir şekilde gizler. |
| `POST /api/admin/categories` / `PUT /api/admin/categories/{id}` / `DELETE /api/admin/categories/{id}?reason=` | `ADMIN` | Kategori oluşturma, yeniden adlandırma ve silme (denetim kayıtlı). |
