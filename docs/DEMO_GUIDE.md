# On dakikalık demo planı

Bu plan, ilgili özellikler kurulup doğrulandıktan sonra kullanılacak bir gösterim sırasıdır; tek başına özelliklerin uygulandığını veya test edildiğini göstermez. Önceden iki ayrı demo hesabı, boş ve izole MySQL veritabanı, Cloudinary kimlik bilgileri ve uygulamanın çalışan sürümü hazırlanmalıdır. Gerçek kimlik bilgilerini ekranda göstermeyin.

| Süre | Gösterim | Kontrol |
| --- | --- | --- |
| 0:00–1:00 | Proje, React ve genel galeri | Gerçek veriler ve boş durum anlaşılır mı? |
| 1:00–2:00 | Kullanıcı kaydı ve giriş | Yeni hesabın master album'ü oluşuyor mu? |
| 2:00–3:00 | Album oluşturma ve iç içe gezinme | Parent-child ilişkisi doğru mu? |
| 3:00–4:15 | Cloudinary görsel yükleme | Görsel gerçekten yüklenip gösteriliyor mu? |
| 4:15–5:15 | Arama ve kategori/etiket filtreleme | Sonuçlar seçili filtrelerle değişiyor mu? |
| 5:15–6:15 | İkinci hesapla beğeni ve yorum | Veriler yenilemeden sonra kalıyor mu? |
| 6:15–7:15 | İletişim isteği ve kabul/reddetme | Yalnız alıcı durumu değiştirebiliyor mu? |
| 7:15–8:15 | Gizli album ve sahiplik | İkinci kullanıcı içeriğe erişemiyor mu? |
| 8:15–9:00 | Thymeleaf sayfası | Gerçek sunucu modelinden HTML üretiliyor mu? |
| 9:00–10:00 | Mimari ve MySQL ilişkileri | API → service → repository → DB akışını açıklayın. |

Yukarıdaki adımlardan önceden doğrulanamayanları sınav öncesinde açıkça belirleyin; çalışmayan veya mock işlemi canlı entegrasyon olarak sunmayın. [Sözlü sınav rehberi](ORAL_EXAM_GUIDE.md) ve [mimari](ARCHITECTURE.md) açıklamalara yardımcı olur.
