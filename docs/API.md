# HTTP API

Bu belge uygulanan route'ları açıklar. İzole MySQL üzerinde doğrulanan HTTP akışları ve henüz doğrulanmamış Cloudinary işlemleri için [README](../README.md) bölümüne bakın.

## Mevcut örnek controller

| Metot ve yol | Girdi | Yanıt |
| --- | --- | --- |
| `GET /hello` | Yok | `{ "message": "Hello, Photo Gallery!", "success": true }` |
| `GET /hello/{name}` | Path'te `name` | `message`, `success` |
| `GET /greet?name=...` | Opsiyonel `name`; varsayılan `Guest` | `message`, `success` |
| `POST /greet` | JSON `{ "name": "..." }` | `message`, `success` |
| `GET /users/count` | Yok | Kullanıcı sayısı; MySQL bağlantısı gerektirir. |


## Sosyal işlemler ve sınıflandırma

Bu bölüm `SocialController` ve `SocialService` kaynaklarından çıkarılmıştır; çalıştırma sonucu değildir. Fotoğraf işlemleri görünürlük kontrolü yapar. Mutasyonlar ve iletişim istekleri kimlik doğrulaması gerektirir; CSRF yapılandırması için security katmanına bakın.

| Metot ve yol | İstek / yanıt |
| --- | --- |
| `GET /api/photos/{id}/comments` | Görülebilen fotoğrafın yorum listesi: `id`, `photoId`, `userId`, `username`, `content`, `createdAt`, `updatedAt`. |
| `POST /api/photos/{id}/comments` | `{ "content": "..." }`; 201. |
| `PUT /api/comments/{id}` | `{ "content": "..." }`; yalnız yorum sahibi, 204. |
| `DELETE /api/comments/{id}` | Yalnız yorum sahibi, 204. |
| `POST /api/photos/{id}/like` | Beğen, 204; tekrarında 409. |
| `DELETE /api/photos/{id}/like` | Beğeniyi kaldır, 204. |
| `GET /api/contacts/incoming` | Giriş yapan kullanıcıya gelen istekler. |
| `GET /api/contacts/outgoing` | Giriş yapan kullanıcının gönderdiği istekler. |
| `POST /api/contacts` | `{ "requesteeId": 1, "message": "..." }`; 201. Kendine istek 400. |
| `PATCH /api/contacts/{id}` | `{ "status": 1 }` kabul veya `{ "status": 2 }` ret; yalnız alıcı, 204. Yanıtlanmış isteğe tekrar yanıt 409. |
| `GET /api/categories` | `{id,name}` listesi. |
| `GET /api/tags` | `{id,tag}` listesi. |

Contact kaydında `id`, `requesterId`, `requesterUsername`, `requesteeId`, `requesteeUsername`, `message`, `status`, `createdAt`, `updatedAt` döner. Status `0` bekliyor, `1` kabul edildi, `2` reddedildi anlamındadır. Yorum içeriği 1–250, iletişim mesajı 1–5000 karakter olmalıdır.

## Kimlik doğrulama

Kaynak: `AuthController` ve `SecurityConfig`. Session cookie ve CSRF koruması kullanılır. State-changing çağrılardan önce `GET /api/csrf` yanıtındaki `headerName` ve `token` ile belirtilen HTTP header'ı gönderin; cookie'yi aynı oturumda koruyun. `frontend/src/api.js` bu akışı gerçekleştirir. Auth sonucu ve CSRF yaşam döngüsü entegrasyon testiyle doğrulanmalıdır.

| Metot ve yol | İstek / yanıt |
| --- | --- |
| `GET /api/csrf` | `{ "token": "...", "headerName": "..." }` |
| `POST /api/auth/register` | `{ "username": "...", "email": "...", "password": "..." }`; 201 ve mevcut kullanıcı DTO'su. Username 3–30 alphanumeric/underscore, parola 8–72 karakter. |
| `POST /api/auth/login` | `{ "username": "...", "password": "..." }`; geçerli kimlik bilgileri ile session oluşturur ve mevcut kullanıcı DTO'sunu döndürür. |
| `GET /api/auth/me` | Oturum gerekir; `{id,username,email,bio,profileImageUrl}`. |
| `POST /api/auth/logout` | Oturumu kapatır, 204. |

Registration service, username/e-posta çakışmasını kontrol eder, parolayı BCrypt ile hash'ler ve kullanıcı ile master album'ü aynı database transaction'ında kaydeder. Public endpoint'te e-posta döndürülmemelidir; burada gösterilen DTO yalnız kayıt/giriş ve mevcut oturum için kullanılır.

## Profiller ve sunucu render'ı

| Metot ve yol | Girdi / yanıt |
| --- | --- |
| `GET /api/users` | Public `{id, username, bio, profileImageUrl}` profilleri. |
| `GET /api/users/{username}` | Aynı public DTO; e-posta ve parola hash'i içermez. |
| `PUT /api/users/me` | Oturum + CSRF gerekir. `{username,email,bio,profileImageUrl}`; çakışan username veya e-posta için 409. URL boş veya HTTP(S) olmalı. Username değiştirilirse session geçersiz kılınır; yeniden giriş gerekir. |
| `GET /portfolio/{username}` | `PortfolioPageController` tarafından üretilen HTML; veritabanından model verisi ve yalnız public album'ler. Bilinmeyen kullanıcı 404. |

## Albümler

Album yanıtı `{id,name,description,parentId,master,private,ownerUsername}` şeklindedir. Sahip dışındaki kullanıcılar private veya silinmiş ata zincirine erişemez.

| Metot ve yol | Girdi / yanıt |
| --- | --- |
| `GET /api/albums?username=...&parentId=...` | Kullanıcıya ait görülebilen album'ler; `parentId` isteğe bağlıdır. Username verilmezse giriş yapan kullanıcı kullanılır. |
| `GET /api/albums/{id}` | Görülebilen bir album. |
| `POST /api/albums` | Oturum + CSRF. `{name,description,parentId,private}`; 201. `parentId` boşsa master album kullanılır. |
| `PUT /api/albums/{id}` | Oturum + CSRF + sahiplik. Aynı JSON; master taşınamaz, döngü yasak. |
| `DELETE /api/albums/{id}?mode=move` | Oturum + CSRF + sahiplik. İçerik parent'a taşınır, seçilen album soft-delete edilir; 204. Özel fotoğraflar public parent'a açılacaksa 409; önce başka private albüme taşıyın. |
| `DELETE /api/albums/{id}?mode=recursive` | Oturum + CSRF + sahiplik. Album ve alt album'ler soft-delete edilir; 204. Master silinemez. |

## Fotoğraflar

| Metot ve yol | Girdi / yanıt |
| --- | --- |
| `GET /api/photos?search=...&category=...&tag=...&albumId=...&page=0&size=20` | Opsiyonel filtreler, `{content,last,number}`. Sayfa 0'dan başlar, size 1–100 arasındadır. |
| `GET /api/photos/{id}` | Görülebilen fotoğrafın metadata'sı. |
| `POST /api/photos` | Oturum + CSRF, `multipart/form-data`: `file`, `title`, `albumId`, opsiyonel `description`, `location`, `categoryId`, virgülle ayrılmış `tags`; 201. |
| `PUT /api/photos/{id}` | Oturum + CSRF + sahiplik; JSON `{title,description,location,albumId,categoryId,tags}`. Hedef album de kullanıcının olmalıdır. |
| `DELETE /api/photos/{id}` | Oturum + CSRF + sahiplik; fotoğraf soft-delete edilir, 204. |
| `GET /api/photos/{id}/image?size=full` | Görünürlük kontrolünden sonra sunucu tarafından iletilen image; `size=thumb` küçük sürüm. Başka boyut 400. |

Fotoğraf yanıtı `id`, `title`, `description`, `location`, `imageUrl`, `thumbnailUrl`, `albumId`, `ownerUsername`, `categoryId`, `tags`, `likeCount`, `liked` içerir. Dosya başlığı JPEG/PNG/WebP olmalı, boyut 10 MiB'ı geçmemelidir. Cloudinary ayarlanmamışsa görüntü işlemi 503, harici yükleme veya delivery hatası 502 döndürebilir. Soft deletion Cloudinary nesnesini hemen silmez; kalıcı cleanup zamanlayıcısı henüz mevcut değildir.
