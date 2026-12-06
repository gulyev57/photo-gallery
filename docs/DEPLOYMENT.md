# Deployment ve Üretim Rehberi (PhotoGallery V2)

> **Durum:** Canlı bulut deployment ve gerçek Cloudinary doğrulaması yetkilendirilmiş bulut altyapısı ve kimlik bilgileri sağlandığında tamamlanacaktır. Yerel paketleme, izole MySQL migration ve HTTP doğrulamaları hazırdır.

## 1. Gerekli Environment Değişkenleri

| Değişken | Zorunluluk | Açıklama |
| --- | --- | --- |
| `DATABASE_URL` | Zorunlu | Örn. `jdbc:mysql://<host>:3306/<db>?serverTimezone=UTC` |
| `DATABASE_USERNAME` | Zorunlu | Yalnızca ilgili veritabanına yetkili MySQL kullanıcısı |
| `DATABASE_PASSWORD` | Zorunlu | Güçlü veritabanı parolası |
| `CLOUDINARY_CLOUD_NAME` | Canlı medya için zorunlu | Cloudinary cloud adı |
| `CLOUDINARY_API_KEY` | Canlı medya için zorunlu | Cloudinary API key |
| `CLOUDINARY_API_SECRET` | Canlı medya için zorunlu | Yalnızca sunucu ortamında tutulur, istemciye verilmez |
| `PHOTOGALLERY_CLEANUP_ENABLED` | Opsiyonel (`true`) | 10 günlük kalıcı temizlik zamanlayıcısını açar/kapatır |
| `PHOTOGALLERY_CLEANUP_RETENTION_DAYS` | Opsiyonel (`10`) | Çöp kutusu saklama süresi (gün) |
| `PHOTOGALLERY_CLEANUP_FIXED_DELAY_MS` | Opsiyonel (`300000`) | Temizlik döngü aralığı (ms) |
| `PHOTOGALLERY_ADMIN_BOOTSTRAP_USERNAME` | İlk kurulumda opsiyonel | Yönetici bootstrap kullanıcı adı (boşsa çalışmaz) |
| `PHOTOGALLERY_ADMIN_BOOTSTRAP_MODE` | Opsiyonel (`promote`) | `promote` (mevcut kullanıcı) veya `create` (yeni hesap) |
| `PHOTOGALLERY_ADMIN_BOOTSTRAP_EMAIL` | `create` modunda zorunlu | Yeni yönetici e-postası |
| `PHOTOGALLERY_ADMIN_BOOTSTRAP_PASSWORD` | `create` modunda zorunlu | En az 12 karakterli güçlü parola (varsayılan şifre yok) |
| `SERVER_SERVLET_SESSION_COOKIE_SECURE` | Üretim HTTPS'de `true` | Oturum çerezini yalnızca HTTPS üzerinden iletir |

## 2. Veritabanı Migration Prosedürü

1. Yeni kurulumda boş bir MySQL 8 veritabanı oluşturun, `database/schema.sql` içindeki `USE photo_gallery;` satırını hedef veritabanınıza uyarlayarak uygulayın (`DROP TABLE` içerdiği için veri olan DB'de asla çalıştırmayın).
2. `database/seed_categories.sql` ile başlangıç kategorilerini yükleyin.
3. `database/migrations/V001__cleanup_jobs.sql` → `V006__analytics_views.sql` dosyalarını sırayla uygulayın.
4. Mevcut MVP veritabanından V2'ye geçerken yalnızca `V001..V006` dosyalarını uygulayın; mevcut veriler korunur.

## 3. Derleme ve Çalıştırma

```sh
cd frontend && npm ci && npm test && npm run build
cd ../backend && mvn clean package
java -jar target/backend-0.0.1-SNAPSHOT.jar
```

## 4. Harita Karo Sağlayıcısı (Map Tiles) Notu

Uygulama varsayılan olarak Leaflet ile OpenStreetMap standart karolarını (`https://tile.openstreetmap.org/{z}/{x}/{y}.png`) ve zorunlu `© OpenStreetMap contributors` atfını kullanır. OpenStreetMap kullanım politikası sınırsız üretim trafiğine izin vermez; yüksek trafikli canlı ortamda ücretli/özel bir karo sağlayıcısına (MapTiler, Stadia, self-hosted OpenMapTiles vb.) geçilmesi gerekir.

## 5. Başlatma Sonrası Sağlık ve Güvenlik Kontrolleri

1. `GET /api/categories` → `200` (MySQL bağlantısı ve kategori tablosu doğrulaması).
2. `GET /`, `/explore`, `/map` → `200` (paketlenmiş React + Leaflet).
3. `GET /portfolio/<username>` → `200` (Thymeleaf SSR).
4. `GET /api/admin/dashboard` anonim → `401`, normal kullanıcı → `403`, yönetici → `200`.
5. Yönetici bootstrap işlemi tamamlandıktan sonra `PHOTOGALLERY_ADMIN_BOOTSTRAP_*` değişkenlerini üretim ortamından kaldırın.
6. Gerçek Cloudinary kimlik bilgileriyle 2 ayrı kullanıcı hesabında yükleme, dönüşümlü teslim ve özel albüm gizliliği doğrulaması yapın.
