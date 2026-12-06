# On Dakikalık Demo Planı (PhotoGallery V2)

Önceden izole bir MySQL veritabanı (`V001..V006` uygulanmış), 2 normal kullanıcı (`alice`, `bob`), 1 bootstrap edilmiş yönetici (`v2admin`) ve Cloudinary kimlik bilgileri hazırlanır.

| Süre | Gösterim | Doğrulanacak Nokta |
| --- | --- | --- |
| 0:00–0:45 | Ana sayfa, Tema değiştirme (Açık/Koyu/Sistem) ve Keşfet | CSS değişkenleri ile yenilemesiz tema geçişi ve galeri filtreleme |
| 0:45–1:45 | Kayıt/Giriş, Master Albüm ve İç İçe Gizli Albümler | Transaction içinde master albüm ve ata gizliliği kalıtımı |
| 1:45–3:00 | Çoklu & Sürükle-Bırak Yükleme + EXIF + Harita Konumu | Kuyruk doğrulama, EXIF kamera paneli, GPS'in varsayılan gizliliği |
| 3:00–4:00 | Çöp Kutusu, Bağımsız Silinme Koruması ve Geri Yükleme | 10 günlük kalan süre, silinen alt albümün korunması, kalıcı temizlik mimarisi |
| 4:00–5:15 | Takip Sistemi, Takip Akışı, Beğeni, Yorum ve Bildirim Merkezi | `bob` etkileşimleri → `alice` okunmamış bildirim rozeti ve okundu akışı |
| 5:15–6:15 | Favori Koleksiyonlar ve Gizlilik Koruması | Albüm vs Koleksiyon farkı; özel/silinen fotoğrafın koleksiyondan düşmesi |
| 6:15–7:15 | Keşfet Haritası (Leaflet) ve Profil Analitiği | Yalnızca onaylı public pinler; açık profil istatistiği vs sahip-özel analitik |
| 7:15–8:30 | Yönetim ve Moderasyon Paneli | Fotoğraf gizleme, mevcut oturumu askıya alma (anında 403), denetim kayıtları |
| 8:30–9:15 | Thymeleaf SSR Portfolyo (`/portfolio/alice`) | Sunucu tarafı HTML render + tema uyumu + özel albüm dışlaması |
| 9:15–10:00 | Mimari, 18 Tablolu Şema ve Dağıtık Tutarlılık Özeti | `ORAL_EXAM_GUIDE.md` eşliğinde mimari savunma |
