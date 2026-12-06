# PhotoGallery (V2)

Fotoğrafçıların iç içe albümlerle portfolyo yayımlaması, topluluk etkileşimi kurması, harita üzerinde fotoğraf keşfetmesi ve verilerini güvenle yönetmesi için geliştirilen Web Design and Programming dönem projesi. Java 21 / Spring Boot 3.5.16 backend, MySQL 8.4 (18 ilişkisel tablo — 9 MVP + 9 V2), React 18 / Vite 8 / Leaflet frontend, sunucu tarafında render edilen Thymeleaf portfolyo sayfası ve kısıtlı (`authenticated`) Cloudinary entegrasyonundan oluşur.

> **Doğrulama durumu:** Gerçek Cloudinary hesabıyla canlı upload/delivery ve bulut deployment henüz yapılmadı (harici kimlik bilgileri ve yetkilendirilmiş bulut ortamı bekleniyor). Tüm 12 V2 özelliği ve MVP akışları 64 backend testi, 7 frontend testi, izole MySQL 8.4 üzerinde 3 hesapla gerçek HTTP/CSRF testi, zamanlanmış cleanup testi ve Headless Google Chrome DOM doğrulamasıyla test edilmiştir.

## Özellikler

### Korunan MVP özellikleri
- Session cookie, BCrypt ve CSRF korumalı kayıt, giriş, çıkış, profil görüntüleme ve düzenleme.
- Kayıt sırasında atomik master albüm oluşturma, iç içe public/private albümler, ata gizliliği kalıtımı, taşıma veya alt ağaçla soft deletion.
- Kategori ve etiket filtreleme, beğeni, yorum, iletişim istekleri (bekliyor / kabul / red) ve `GET /portfolio/{username}` Thymeleaf SSR sayfası.

### PhotoGallery V2 özellikleri (12 özellik)
1. **Çöp Kutusu ve Geri Yükleme:** Silinen albüm ve fotoğrafların listelenmesi, 10 günlük saklama süresi/kalan gün gösterimi, sahip-özel korumalı önizleme, bağımsız silinmiş alt kaynakların korunması, silinmiş albümdeki fotoğraf için aktif hedef albüm seçimi.
2. **10 Gün Sonra Otomatik Kalıcı Silme:** `media_cleanup_jobs` tablosu üzerinde `PENDING → IN_PROGRESS → COMPLETED / RETRY / FAILED / CANCELLED` durum makinesi, `FOR UPDATE SKIP LOCKED` ile eşzamanlılık güvenliği, çökme sonrası kurtarma ve geri yükleme-temizlik yarış koruması.
3. **Çoklu Fotoğraf Yükleme:** Sıralı kuyruk (`uploadQueue.js`), dosya başına bağımsız doğrulama ve durum takibi, yalnızca başarısız öğeleri yeniden deneme, en fazla 20 dosya / dosya başına 10 MB sınırı, DB hatasında kalıcı yetim asset telafi işi.
4. **Sürükle-Bırak Yükleme:** Klavye erişilebilir drop-zone, canlı önizleme ve `URL.revokeObjectURL` bellek temizliği.
5. **EXIF Fotoğraf Bilgileri:** `metadata-extractor` ile kamera/lens/ISO/diyafram/enstantane/odak/çözünürlük/yönelim çıkarımı; seri numaraları saklanmaz, gömülü GPS varsayılan olarak gizlidir, Cloudinary tesliminde `angle("exif")` + `flags("strip_profile")` uygulanır.
6. **Koyu / Açık / Sistem Teması:** CSS değişkenleri, `localStorage` kalıcılığı, açılışta parlamayı (FOUC) önleyen inline script ve Thymeleaf `/portfolio/{username}` tema uyumu.
7. **Takip Sistemi ve Takip Akışı:** Veritabanı kısıtlı takip/takipten çıkma, kendi kendini takip ve tekrar engeli, takipçi/takip edilen listeleri ve yalnızca herkese açık aktif içerikleri gösteren `/api/follows/feed`.
8. **Kalıcı Bildirim Sistemi:** Takip, beğeni, yorum ve iletişim istekleri için MySQL tabanlı bildirimler, okunmamış sayacı, tekil/toplu okundu işaretleme ve okuma sırasında hedef görünürlük denetimi.
9. **Favori Fotoğraf Koleksiyonları:** Orijinal sahipliği ve depolamayı kopyalamadan özel koleksiyonlar, hızlı "Favoriler" kaydı ve dinamik gizlilik/silinme filtrelemesi.
10. **Harita Tabanlı Fotoğraf Keşfi:** Leaflet + OpenStreetMap karoları, açık kullanıcı onayıyla koordinat yayınlama (`location_published`), isteğe bağlı EXIF GPS önerisi, çakışan işaretçilerin ayrıştırılması ve sınırlı (`limit<=200`) harita sorgusu.
11. **Profil Analitiği ve İstatistikler:** Herkese açık profil özetleri ile sahip-özel analitik paneli ayrımı, N+1 içermeyen SQL toplulaştırmaları, IP saklamadan günlük tekilleştirilmiş görüntülenme (`photo_views`), 30 günlük yükleme SVG grafiği.
12. **Yönetim ve Moderasyon Paneli:** Veritabanı destekli `USER`/`ADMIN` RBAC, `SuspensionFilter` ile mevcut oturumun anında geçersiz kılınması, geri alınabilir fotoğraf/yorum gizleme, kategori yönetimi, zorunlu gerekçeli denetim kayıtları (`moderation_actions`) ve varsayılan şifresiz opt-in yönetici bootstrap mekanizması.

## Gereksinimler

- JDK 21 ve Maven 3.9+
- Node.js `^20.19.0 || >=22.12.0` ve npm
- MySQL 8.4 (veya 8.0+)
- Canlı görüntü yükleme/teslimi için Cloudinary hesabı (`CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`)

## Veritabanı Kurulumu ve Migration Sırası

`database/schema.sql`, `USE photo_gallery` ve `DROP TABLE IF EXISTS` içerir. **Mevcut veri içeren bir veritabanında asla çalıştırmayın.** Yeni ve izole bir veritabanı için:

```sh
mysql -u root -p -e "CREATE DATABASE photogallery_v2 CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"
sed 's/^USE photo_gallery;/-- isolated/' database/schema.sql | mysql -u root -p photogallery_v2
mysql -u root -p photogallery_v2 < database/seed_categories.sql
for f in database/migrations/V00*.sql; do
  mysql -u root -p photogallery_v2 < "$f"
done
```

Mevcut bir MVP veritabanını yükseltirken yalnızca `database/migrations/V001__cleanup_jobs.sql` → `V006__analytics_views.sql` dosyalarını sırayla uygulayın; ayrıntılar [database/migrations/README.md](database/migrations/README.md) içindedir.

## Yerel Çalıştırma ve Yönetici Bootstrap

Tek paketlenmiş JAR ile çalıştırma:

```sh
cd frontend && npm ci && npm test && npm run build
cd ../backend && mvn clean package
DATABASE_URL="jdbc:mysql://127.0.0.1:3306/photogallery_v2?serverTimezone=UTC" \
DATABASE_USERNAME="photo_gallery" \
DATABASE_PASSWORD="<parola>" \
java -jar target/backend-0.0.1-SNAPSHOT.jar
```

İlk yönetici hesabını güvenli şekilde oluşturmak veya mevcut kullanıcıyı yükseltmek için (hiçbir varsayılan parola yoktur):

```sh
# Mevcut kullanıcıyı yönetici yapma:
PHOTOGALLERY_ADMIN_BOOTSTRAP_USERNAME="omer" \
PHOTOGALLERY_ADMIN_BOOTSTRAP_MODE="promote" \
java -jar backend/target/backend-0.0.1-SNAPSHOT.jar

# Veya en az 12 karakterli güçlü parola ile yeni yönetici oluşturma:
PHOTOGALLERY_ADMIN_BOOTSTRAP_USERNAME="admin_user" \
PHOTOGALLERY_ADMIN_BOOTSTRAP_MODE="create" \
PHOTOGALLERY_ADMIN_BOOTSTRAP_EMAIL="admin@example.com" \
PHOTOGALLERY_ADMIN_BOOTSTRAP_PASSWORD="<en-az-12-karakter>" \
java -jar backend/target/backend-0.0.1-SNAPSHOT.jar
```

Geliştirme modunda backend (`cd backend && mvn spring-boot:run`) ve frontend (`cd frontend && npm run dev`) ayrı terminallerde çalıştırılabilir.

## Belgeler

- [Mimari ve V2 ER diyagramı](docs/ARCHITECTURE.md)
- [HTTP API referansı (MVP + V2)](docs/API.md)
- [Deployment ve üretim güvenliği](docs/DEPLOYMENT.md)
- [10 dakikalık demo planı](docs/DEMO_GUIDE.md)
- [Türkçe sözlü sınav rehberi (MVP + V2)](docs/ORAL_EXAM_GUIDE.md)
- [Veritabanı migration rehberi](database/migrations/README.md)
