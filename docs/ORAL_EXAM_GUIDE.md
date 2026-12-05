# Sözlü sınav çalışma rehberi

Bu rehber kavramları repository'deki kodla ilişkilendirir. Gerçek uygulama durumu için kaynak dosyalarına, [README](../README.md) ve [API belgesine](API.md) bakın; şemada bir alan bulunması ilgili işlevin çalıştığının kanıtı değildir.

## İstekten veritabanına

1. `PhotoGalleryApplication` Spring Boot giriş noktasıdır. `@SpringBootApplication` component scanning ve auto-configuration'ı başlatır: classpath ve yapılandırmaya göre Spring bean'leri, örneğin web sunucusu ve JPA altyapısı, hazırlanır. Auto-configuration mevcut veritabanında doğru tablo ve verilerin bulunduğunu garanti etmez.
2. Controller gelen HTTP isteğini karşılar; service iş kuralını ve transaction sınırını, repository veritabanı erişimini yönetir. Constructor injection, Spring'in gereken bağımlılığı nesne oluşturulurken sağlamasıdır. Bu IoC'dir: bağımlılıkları her sınıf kendi içinde üretmek yerine container bağlar.
3. DTO yalnızca API için gereken alanları taşır. Entity ise veritabanı eşlemesidir. Entity'yi doğrudan JSON'a çevirmek parola hash'i veya özel e-posta gibi bilgileri açığa çıkarabilir ve ilişkilerde recursive serialization sorununa yol açabilir.
4. `UserRepository`, `JpaRepository<User, Long>` genişletir. Spring Data, genel persistence işlemleri için implementasyon sağlar; `findById` sonucu bulunamayabileceği için `Optional` döner. `ResponseEntity`, HTTP status, header ve body üzerinde açık kontrol sağlar.
5. JPA Java persistence API'sidir; Hibernate bu projede kullanılan JPA sağlayıcısıdır. Entity ve ilişki mapping'leri SQL tablolarını temsil eder. Repository sorguları Hibernate üzerinden SQL'e dönüşür. `@Transactional` ile bir iş kuralındaki ilişkili DB değişiklikleri tek transaction olarak commit veya rollback edilir; Cloudinary gibi dış servisler aynı DB transaction'ının parçası değildir.

## HTTP ve güvenlik

REST API kaynakları URL ile tanımlar; GET okuma, POST oluşturma veya işlem başlatma, PUT/PATCH güncelleme, DELETE silme amacı taşır. 200 başarılı yanıtı, 201 oluşturmayı, 204 boş başarılı yanıtı; 400 geçersiz girdiyi, 401 kimlik doğrulama gereğini, 403 yetki eksikliğini, 404 bulunamayan kaynağı ve 409 çakışmayı belirtir. Somut endpoint davranışını kaynak ve [API.md](API.md) üzerinden doğrulayın.

Authentication kullanıcının kim olduğunu; authorization o kullanıcının belirli işlemi yapıp yapamayacağını belirler. Parolalar geri çevrilebilir şifreleme ile değil, uygun password hash algoritmasıyla saklanmalıdır. BCrypt gibi yavaş ve salt içeren hash işlevleri, parola veritabanı sızdığında tahmin maliyetini artırır. Hash değeri istemciye döndürülmez. Session cookie kullanan state-changing isteklerde CSRF koruması gerekir; yalnızca tarayıcıda butonu gizlemek yetkilendirme değildir.

## Veri modeli

[Şema ve ER diyagramı](ARCHITECTURE.md) dokuz tabloyu gösterir. `users` ve `albums` bire-çok; `albums` kendi içinde parent-child; `albums` ve `photos` bire-çok ilişkilidir. `photo_tags` çoktan-çoğa ilişkiyi, `likes` aynı kullanıcı/fotoğraf çiftine yalnız bir kez izin veren composite key'i taşır. `comments` her yorum için ayrı ID kullanır. `contact_requests` aynı kullanıcıya istek göndermeyi DB check constraint ile engeller.

`albums.master_owner_id`, `is_master=1` için `user_id` değerini alan generated column'dur; unique constraint kullanıcı başına **en fazla** bir master album sağlar. Kullanıcı için **en az** bir master oluşması ayrıca uygulama transaction'ında sağlanmalıdır. Parent ve user'ı birlikte bağlayan foreign key farklı kullanıcıya ait parent'ı engeller. Döngüsüzlük, ata gizliliği ve soft deletion filtreleri yalnızca bu DDL ile tamamen garanti edilmez.

Soft deletion satırı hemen silmek yerine silinme bilgisini tutar. Okuma sorguları ve hiyerarşideki alt kaynaklar bu işareti dikkate almazsa silinmiş içerik tekrar görünür. Uzaktaki görselin silinmesi ayrı bir operasyondur; erteleme ve geri alma desteği ancak kod ve testlerle doğrulanır.

## İstemci, görüntü ve yapılandırma

React component'i kullanıcı arayüzünün parçasıdır. State değişince React yeniden render eder; hook'lar component içindeki state ve yaşam döngüsüyle ilgili işlemleri yönetmeye yarar. Client-side rendering'de tarayıcı JavaScript çalıştırıp API verisiyle arayüzü oluşturur. Thymeleaf server-side rendering'de Spring MVC model verisini sunucuda HTML'e işler; tarayıcı sonuç HTML'ini alır.

`multipart/form-data`, dosya ve alanları aynı HTTP isteğinde bölümler halinde taşır. Cloudinary bir dış API'dir: sunucudan yetkili upload, public ID saklama ve dönüşümlü delivery gerektirir. Bir URL'nin arayüzde gizlenmesi private görsele gerçek erişim kontrolü sağlamaz. Sunucu tarafı tip ve boyut doğrulaması, tarayıcıdaki kontrolden bağımsız gereklidir.

Environment variable, çalışma ortamına göre yapılandırma sağlar; şifreyi Git'e eklememeye yardımcı olur fakat değerlerin loglara veya istemci koduna taşınmaması da gerekir. Deployment sırasında uygulama, erişilebilir MySQL ve Cloudinary yapılandırması birlikte çalışmalıdır; yalnızca build almak canlı deployment kanıtı değildir.

## Olası sorular

**Neden DTO?** API kontratını ve görünür alanları persistence modelinden ayırmak; gereksiz veya gizli veriyi göndermemek için.

**Neden service katmanı?** İş kuralları ve transaction sınırları controller'lardan bağımsız ve tekrar kullanılabilir olur.

**Unique constraint varken kayıt sırasında neden kontrol yapılır?** Kontrol anlaşılır bir hata döndürebilir; eşzamanlı iki istekte yarış olabileceği için veritabanı unique constraint yine gereklidir.

**Transaction Cloudinary upload'ı geri alır mı?** Hayır. DB rollback, dış HTTP isteğini geri alamaz; başarısız kayıttan sonra compensating cleanup veya kalıcı bir uzlaştırma mekanizması gerekir.

**`Optional.empty()` ne demek?** Sorgu sonucu bulunmadığını ifade eder; API bunu uygun bağlamda 404'e çevirebilir.

**Master album constraint tam olarak neyi garanti eder?** Generated-column unique constraint en fazla bir master'ı, parent check ise master'ın parent'ının olmamasını sağlar. Oluşturma transaction'ı olmadan her kullanıcıda master bulunması garanti edilmez.

**Private parent'ın public child'ı herkese açık mı?** Gereksinime göre hayır; tüm ata zinciri kontrol edilmelidir. Bunun gerçekten sağlandığı uygulama ve testlerden doğrulanmalıdır.

**React ve Thymeleaf nasıl ayrılır?** React tarayıcıda component ve state ile ekranı kurar; Thymeleaf modelden sunucu tarafında HTML üretir. API verisi kullanılması tek başına SSR değildir.

## Sosyal kodu okuma

`backend/src/main/java/com/photogallery/backend/social/SocialController.java` HTTP route'larını; `SocialService.java` sosyal işlemlerin doğrulama ve SQL kodunu içerir. Bu bölüm `JdbcTemplate` kullanır: SQL'deki `?` yer tutucularına değerler parametre olarak bağlanır. `requireVisiblePhoto` album ata zincirini dolaşıp silinmişlik ve privacy durumunu kontrol eder; `HashSet` tekrar ziyaret edilen album'ü tespit etmeye yardımcı olur. `respond` yalnız istek alıcısına ve henüz bekleyen isteğe izin verir; 0 bekliyor, 1 kabul ve 2 ret demektir. Çalışma zamanı ve yetki senaryoları ayrıca test edilmelidir.

## Kimlik kodunu okuma

`config/SecurityConfig.java` Spring Security filter chain, `UserDetailsService` ve `BCryptPasswordEncoder` tanımlar. `controller/AuthController.java` `AuthenticationManager` ile kullanıcıyı doğrular ve `HttpSessionSecurityContextRepository` ile güvenlik context'ini oturuma kaydeder. `service/RegistrationService.register` kullanıcı ve master album kayıtlarını aynı transaction içinde yapar. `frontend/src/api.js`, her mutasyon öncesi `/api/csrf` üzerinden token alıp dönen header adına yazar. Bunların gerçek HTTP, DB ve tarayıcı davranışı ayrıca test edilmelidir.

## Album ve fotoğraf kodunu okuma

`controller/AlbumController.java` HTTP yöntemlerini `service/AlbumService.java`'ya aktarır. `AlbumAccess.isVisible` silinmiş ataları; `isPublic` ayrıca private ataları kontrol eder. Album update, kendi alt album'ünü parent seçerek döngü oluşturulmasını önlemek için parent zincirini dolaşır. `delete(...,"move")` doğrudan fotoğrafları ve child album'leri parent'a taşır; `delete(...,"recursive")` alt album ağacını soft-delete eder. Master album normal silinemez veya taşınamaz.

`PhotoController` multipart upload kabul eder. `PhotoService.create` önce metadata ve sahipliği kontrol eder, `CloudinaryService.upload` çağırır, ardından database transaction'ında fotoğraf ve etiketleri kaydeder. DB işlemi başarısızsa uzak dosyayı silmeye çalışır; silme de başarısız olursa otomatik kalıcı yeniden deneme yoktur. Cloudinary'ye `authenticated` tipinde yüklenen görsel için server-side imzalı dönüşüm URL'si üretilir; `GET /api/photos/{id}/image` erişim kontrolünden sonra görseli tarayıcıya iletir. Cloudinary gerçek kimlik bilgileriyle canlı doğrulanmamıştır.

`PhotoService.list` görünürlükten sonra başlık, açıklama, konum, category ve tag filtreleri uygular. `Page` DTO'su sonuç, sayfa numarası ve son sayfa bilgisini taşır. Mevcut sürümde bütün eşleşmeler bellekte işlendiğinden veri büyüdüğünde veritabanında filtreleme ve pagination daha verimli olur. `deletedAt` işaretlenmesi uzaktaki asset'i silmez; restore ve gecikmeli kalıcı silme henüz tamamlanmış değildir.

`PortfolioPageController` modeline public profil ve görünür albümler koyar; `portfolio.html` Thymeleaf `th:text` ile sunucuda HTML üretir ve kullanıcı metnini escape eder. `ProfileControllerTest`, mock repository'ler ve gerçek Thymeleaf engine ile bu render'ı sınar; gerçek MySQL entegrasyonunu tek başına kanıtlamaz.
