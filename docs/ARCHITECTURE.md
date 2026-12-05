# Mimari ve veri modeli

> Bu belge kaynak kodla birlikte değerlendirilmelidir. Bir şema sütununun bulunması, onu kullanan işlevin tamamlandığını veya doğrulandığını tek başına göstermez.

## Veritabanı

`database/schema.sql` MySQL 8.4 ile oluşturulmuş bir şema dökümüdür. Dosyada `DROP TABLE IF EXISTS` ve `USE photo_gallery` vardır: **mevcut verileri içeren bir veritabanında çalıştırmayın**. `users` → `albums` → `photos` ana ilişkiyi oluşturur. Fotoğraflar isteğe bağlı kategoriye ve çok sayıda etikete bağlanır. Beğeni ve yorumlar kullanıcı ve fotoğrafa; iletişim istekleri iki kullanıcıya bağlıdır.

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
```

Önemli kısıtlar:

- `users.username`, `users.email`, kategori adı, etiket değeri ve Cloudinary public ID benzersizdir.
- `albums` içinde `(parent_album_id, user_id)` foreign key, parent ile child sahibinin aynı olmasını zorlar. Master album'ün parent'ı null; diğerlerininki dolu olmalıdır. Üretilmiş `master_owner_id` ve unique constraint en fazla bir master album'e izin verir; her kullanıcıda en az bir tane bulunduğunu tek başına garanti etmez.
- `likes` ve `photo_tags` composite primary key kullanır; aynı çiftin yinelenmesini veritabanı engeller.
- `photos.album_id` zorunludur; category silindiğinde ilişkili alan `NULL` olur. `contact_requests` kendine istek gönderilmesini engeller ve status değerini 0, 1 veya 2 ile sınırlar.
- `albums.deleted_at`, `albums.effective_deleted` ve `photos.deleted_at` soft deletion için alanlardır. DDL tek başına alt kaynakların filtrelenmesini veya zamanlanmış temizliği gerçekleştirmez.

## Katmanların sorumlulukları

Spring MVC controller HTTP isteği ve yanıtından; service iş kurallarından ve transaction sınırından; Spring Data repository kalıcılık işlemlerinden sorumludur. Entity ilişkisel veriyi, DTO ise dışarıya açılan veya istemciden kabul edilen veriyi tanımlar. Parola hash'i ve e-posta gibi alanların bir entity içinde bulunması, public API'de yayımlanabilecekleri anlamına gelmez. Uygulanan katmanlar ve route'lar için [API.md](API.md) ve kaynak kodu inceleyin.

React istemcisi tarayıcıda JavaScript çalıştırarak API'den veri alır. Thymeleaf ise Spring MVC'nin modeline koyduğu veriyi sunucuda HTML'e dönüştürür. Bu iki yaklaşımın aynı projede bulunması, bir statik HTML dosyasının server-side rendering olduğu anlamına gelmez.

### Sosyal işlemler

`social/SocialController` yorum, beğeni, iletişim isteği ve kategori/etiket listeleme HTTP uçlarını `SocialService`'e aktarır. Sosyal katman, mevcut composite-key tablolarında işlem için JPA yerine parametreli SQL ve Spring `JdbcTemplate` kullanır. `SocialService.requireVisiblePhoto`, fotoğraf ve album atalarını denetleyerek silinmiş veya yetkisiz özel içeriği reddetmeyi amaçlar. `@Transactional` sosyal mutation'ları kapsar. Bu tasarımın runtime davranışı ve başka endpoint'lerle tutarlılığı test edilmelidir.

### Kimlik doğrulama

`config/SecurityConfig`, Spring Security ve BCrypt encoder kurar. `controller/AuthController`, kayıt, giriş, mevcut kullanıcı ve CSRF token uçlarını tanımlar. `service/RegistrationService.register`, kullanıcı ile master album'ü tek transaction'da kaydeder. Login sonrasında Spring Security context HTTP session'a kaydedilir; mevcut session varsa session ID değiştirilir. Logout Spring Security tarafından yönetilir. `frontend/src/api.js`, mutasyon öncesi CSRF token alıp tanımlanan header'da gönderir. Bu açıklama kaynak kodu davranışını anlatır; gerçek kullanıcı ve veritabanıyla doğrulama ayrıca yapılmalıdır.

## Uygulama akışı

```mermaid
flowchart LR
    Browser[Tarayıcı] --> React[React / Vite]
    Browser --> MVC[Spring MVC + Thymeleaf]
    React --> API[Spring REST controllers]
    API --> Services[Service ve erişim kuralları]
    MVC --> JPA
    Services --> JPA[Spring Data JPA]
    Services --> JDBC[JdbcTemplate]
    JPA --> DB[(MySQL)]
    JDBC --> DB
    Services --> Cloud[Cloudinary API]
```

`AlbumController` ve `AlbumService`, album CRUD ve hierarchy kurallarını; `PhotoController` ve `PhotoService`, fotoğraf metadata'sı, upload, etiketler ve filtrelemeyi yönetir. `AlbumAccess` her album için silinmişlik ve gerektiğinde tüm ataların gizliliğini kontrol eder. `PhotoRepository`, `AlbumRepository` ve `UserRepository` JPA üzerinden erişir; etiket, beğeni ve sosyal işlemlerin bir bölümü parametreli `JdbcTemplate` sorgularını kullanır. Fotoğraf listeleme şimdilik veritabanından tüm silinmemiş kayıtları alıp filtreleme ve pagination'ı bellekte yapar; büyük veri setleri için uygun değildir.

`CloudinaryService` yüklemeyi sunucu tarafında `authenticated` delivery türüyle yapar. `PhotoController` image endpoint'i önce `PhotoService.publicId` ile görünürlüğü kontrol eder; sonra sunucu imzalı dönüşüm URL'sinden görseli getirip istemciye döndürür. 600 ve 1600 piksel `limit` dönüşümleri kullanılır. Bu kontrolün doğru yapılandırılmış Cloudinary hesabında gerçekten kısıtlı delivery sağladığı canlı olarak henüz doğrulanmadı. Upload başarılı olup DB transaction başarısız olursa silme denenir; telafi silmesinin hata vermesi durumunda log dışında kalıcı tekrar mekanizması yoktur. Soft-delete edilen asset'ler için restore arayüzü veya on günlük otomatik kalıcı cleanup yoktur.

`PortfolioPageController` kullanıcı ve public album listesini model olarak `templates/portfolio.html` içine gönderir. Thymeleaf `th:text` ile verileri HTML'e işler ve escape eder. React `frontend/src/main.jsx` içindeki route'larla tarayıcıda render eder; `frontend/src/api.js` isteklerde aynı origin session ve CSRF token kullanır. Vite development proxy `/api` ve `/portfolio` isteklerini backend'e iletir. Production build önce Vite ile üretilirse Maven çıktıyı Spring Boot JAR içine kopyalar; `FrontendController` bilinen React route'larını index'e yönlendirir. HTTPS reverse proxy önerilir; hazır ve doğrulanmış hosting altyapısı mevcut değildir.
