# PhotoGallery

Fotoğrafçıların albümler içinde portfolyo yayımlaması için geliştirilen üniversite Web Design and Programming projesi. Java 21 / Spring Boot backend'i, MySQL şeması, React / Vite frontend'i, Thymeleaf ile sunucu tarafında render edilen profil sayfası ve Cloudinary entegrasyonu içerir.

> Gerçek Cloudinary hesabıyla upload/delivery, canlı deployment ve tarayıcıyla görsel doğrulama henüz yapılmadı. İzole MySQL üzerinde iki hesapla HTTP akışları sınandı; ayrıntılar aşağıdadır.

## Kaynak kodundaki özellikler

- Session ve CSRF korumalı kayıt, giriş, çıkış, profil görüntüleme ve düzenleme.
- İç içe public/private album'ler, album taşıma veya alt ağaçla soft deletion; fotoğraf yükleme, metadata düzenleme ve soft deletion.
- Etiket ve kategori filtreleme, beğeniler, yorumlar ve kabul/red destekli iletişim istekleri.
- `GET /portfolio/{username}` adresinde veritabanı modelinden render edilen Thymeleaf sayfası; React istemcisi ayrı bir geliştirme sunucusunda çalışır.

Bu liste kodda bulunan işlevlerdir; tamamının canlı servislerle doğrulandığı anlamına gelmez.

## Gereksinimler

- JDK 21 ve Maven
- Node.js `^20.19.0 || >=22.12.0` ve npm (Vite 8 gereksinimi; Node 21 desteklenmez)
- MySQL 8 (şema MySQL 8.4 dump'ıdır)
- Görüntü işlemleri için Cloudinary hesabı ve sunucu tarafı kimlik bilgileri

## Veritabanı güvenliği ve kurulum

`database/schema.sql`, `USE photo_gallery` ve `DROP TABLE IF EXISTS` içerir. **Mevcut veri içeren bir database üzerinde çalıştırmayın**. MySQL'in yeni ve izole bir test instance'ında önce boş bir `photo_gallery` database oluşturun, sonra dump'ı uygulayın. Aynı adlı bir database zaten varsa durun ve ayrı bir instance kullanın.

```sh
mysql -u root -p -e "CREATE DATABASE photo_gallery CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"
mysql -u root -p photo_gallery < database/schema.sql
mysql -u root -p photo_gallery < database/seed_categories.sql
```

Uygulama için yetkileri yalnızca bu database ile sınırlı ayrı bir MySQL hesabı kullanın. Database erişim bilgilerini environment üzerinden sağlayın; gerçek değerleri Git'e eklemeyin. `spring.jpa.hibernate.ddl-auto=none` nedeniyle Hibernate şemayı oluşturmaz; migration varsa yalnızca talimatlarını ve hedefi kontrol ettikten sonra uygulayın.

`.env.example` dosyasını `.env` olarak kopyalayıp yerel değerlerle doldurun. Shell'de environment'a almak için, proje kökünde aşağıdaki komutları çalıştırın; `.env` dosyası shell sözdizimine uygun olmalıdır:

```sh
cp .env.example .env
# .env içindeki örnek değerleri kendi bilgilerinizle değiştirin
set -a
source .env
set +a
```

`DATABASE_URL`, `DATABASE_USERNAME` ve `DATABASE_PASSWORD` MySQL için; `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` Cloudinary entegrasyonu için ayrılmıştır. Cloudinary dashboard'undan ürün ortamı cloud name ve API key/secret değerlerini alın, sadece sunucu ortamına girin. Gizli dosyayı, terminal çıktısını veya API secret'ı paylaşmayın. Spring Boot `.env` dosyasını otomatik okumaz; backend'i yukarıda environment ayarlanan shell'den başlatın.

## Yerel çalıştırma

Backend:

```sh
cd backend
mvn test
mvn spring-boot:run
```

Frontend, ayrı terminalde:

```sh
cd frontend
npm install
npm test
npm run dev
```

Vite geliştirme proxy'si `/api` ve `/portfolio` isteklerini `localhost:8080` backend'ine yönlendirir. Vite tarafından yazdırılan yerel URL'yi kullanın; Thymeleaf örneği `http://localhost:8080/portfolio/<username>` adresindedir. Tek JAR üretmek için önce frontend'i, ardından backend'i derleyin:

```sh
cd frontend && npm ci && npm run build
cd ../backend && mvn clean package
java -jar target/backend-0.0.1-SNAPSHOT.jar
```

Maven mevcut `frontend/dist` içeriğini JAR içindeki `static` dizinine kopyalar. React, API ve Thymeleaf aynı origin altında sunulur. `dist` yoksa backend yine derlenebilir ama React içeriği JAR'da bulunmaz.

## Doğrulama ve bilinen sınırlar

2026-12-06 tarihinde Java 21 üzerinde `mvn test` ile 14 test, Node 24.8.0 üzerinde `npm test` ve `npm run build` başarılı oldu. MySQL 8.4'ün ayrı, geçici instance'ında iki hesapla kayıt, giriş/çıkış, duplicate kayıt, master albüm, yetki, private ata ve cycle, albüm silme, sosyal işlemler, arama/etiket ve gerçek DB verisiyle Thymeleaf HTML HTTP üzerinden sınandı. Fotoğraf metadata'sı için yalnız bu test veritabanına sentetik Cloudinary ID eklendi; bu bir canlı upload testi değildir. Paketlenmiş JAR'da `/explore` ve `/api/categories` kontrol edildi.

- Fotoğraf yüklemeleri Cloudinary `authenticated` türündedir; uygulama erişim kontrolü sonrasında sunucu imzalı URL'den görseli alıp istemciye aktarır. Hesapla canlı upload, transformation ve delivery doğrulanmalıdır.
- Fotoğraf ve album silme soft deletion uygular. Geri yükleme ve yaklaşık on gün sonra kalıcı Cloudinary silme için tamamlanmış bir zamanlayıcı yoktur; uzak dosyalar korunur. Upload sonrası database hatasında uzak dosyayı silme denenir; bu telafi de başarısız olursa log kaydı dışında kalıcı yeniden deneme yoktur.
- Photo arama/sayfalama şu anda eşleşmeleri bellekte filtreler; büyük veri hacimleri için veritabanı seviyesinde pagination gerekir.
- Private bir albümün doğrudan fotoğraflarını public parent'a taşıyarak silmek 409 döndürür; fotoğrafları önce private bir albüme taşıyın. Alt albümler gerekirse private yapılır.
- Canlı deployment, harici erişim, gerçek Cloudinary ve tarayıcı üzerinden ana akışlar ayrıca doğrulanmalıdır. Browser automation host'u bu oturumda kullanılamadı.

## Belgeler

- [Mimari ve veritabanı diyagramı](docs/ARCHITECTURE.md)
- [API](docs/API.md)
- [Deployment](docs/DEPLOYMENT.md)
- [Demo planı](docs/DEMO_GUIDE.md)
- [Türkçe sözlü sınav rehberi](docs/ORAL_EXAM_GUIDE.md)

React tarayıcıda çalışır ve API aracılığıyla veri alır; Thymeleaf ise MVC modelindeki verileri sunucuda HTML'e dönüştürür. Gerçek Thymeleaf route'unun kullanılabilirliği ve kapsamı için API belgesine bakın.
