# Deployment rehberi

Bu proje için erişilebilir bir deployment URL'si henüz doğrulanmış değildir. Bulut sağlayıcısında kaynak oluşturulması veya herkese açık hale getirilmesi ayrıca kullanıcının yetkilendirmesine ve gerekli altyapıya bağlıdır.

## Hazırlık

1. Java 21 çalıştırabilen bir ortam, MySQL 8 ve Cloudinary hesabı hazırlayın. Üretim veritabanını internete gereksiz yere açmayın; sadece uygulamaya gerekli yetkileri verin ve yedekleme planlayın.
2. Ayrı, boş bir veritabanı kullanın. [`database/schema.sql`](../database/schema.sql) `USE photo_gallery` ve `DROP TABLE` içerir. Var olan veri içeren bir database üzerinde kesinlikle çalıştırmayın. Önce hedef sunucu ve database adını doğrulayın; ayrıca gerekli migration'ları inceleyin.
3. `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` değerlerini sağlayıcının secret yönetimi veya environment variable mekanizması ile sunucuya verin. API secret'ı frontend build değişkenlerine, repository'ye veya loglara koymayın. Geçerli değişken adları ve başlatma komutları için [README](../README.md) ve backend config dosyasına bakın.
4. Önce `cd frontend && npm ci && npm run build`, sonra `cd ../backend && mvn clean package` çalıştırın. Maven mevcut frontend build'ini JAR'a kopyalar. `java -jar backend/target/backend-0.0.1-SNAPSHOT.jar` ile başlatın.
5. HTTPS reverse proxy'sini uygulamaya yönlendirin. React, `/api/` ve `/portfolio/` aynı origin üzerinden sunulur; bilinen React yolları `FrontendController` ile index'e iletilir. TLS, secure session cookie (`SERVER_SERVLET_SESSION_COOKIE_SECURE=true`), firewall ve database ağ erişimini sağlayıcıya göre kurup doğrulayın.
6. HTTPS üzerinden ana sayfayı, `GET /api/users`, login/logout akışını, `/portfolio/<username>` ve bir Cloudinary upload/delivery işlemini gerçek kimlik bilgileriyle doğrulayın. Gizli albümleri ikinci bir hesapla sınayın. Servis loglarını secret sızdırmadan inceleyin. Özel bir health endpoint'i tanımlı değildir; `GET /api/users` veritabanına bağlı bir uygulama kontrolüdür, altyapının tüm bağımlılıklarını kapsamlı şekilde doğrulamaz.

Üretim adresi ancak bu kontrollerin sonucu gözlemlendikten sonra belgelenmelidir. Testler ve canlı Cloudinary doğrulaması gerçekleştirilmediyse başarıyla çalıştıkları varsayılmamalıdır.
