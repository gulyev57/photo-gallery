import React from 'react';
import { Link } from 'react-router-dom';

export function AnalyticsPage({ useLoad, State, Empty, PageHeading }) {
  const analytics = useLoad('/api/analytics/me');
  const d = analytics.data;
  const activity = d?.recentUploadActivity || [];
  const topPhotos = d?.topLikedPhotos || [];
  const maxUploads = Math.max(1, ...activity.map(item => Number(item.uploads || 0)));

  return (
    <div className="page">
      <PageHeading eyebrow="KİŞİSEL ANALİTİK" title="İstatistiklerin.">
        Kendi hesabına ait aktif fotoğraf, albüm, takipçi, beğeni, yorum ve görüntülenme verileri (özel albümlerin yalnızca sana görünür).
      </PageHeading>
      <State value={analytics}>
        {d && (
          <>
            <div className="stat-grid">
              <div className="stat-card">
                <span>Aktif Fotoğraf</span>
                <strong>{d.totalActivePhotos}</strong>
                <small>{d.publicActivePhotos} açık · {d.privateActivePhotos} özel</small>
              </div>
              <div className="stat-card">
                <span>Aktif Albüm</span>
                <strong>{d.totalActiveAlbums}</strong>
                <small>{d.publicActiveAlbums} açık · {d.privateActiveAlbums} özel</small>
              </div>
              <div className="stat-card">
                <span>Takipçi / Takip</span>
                <strong>{d.followers} / {d.following}</strong>
                <small>Topluluk erişimi</small>
              </div>
              <div className="stat-card">
                <span>Toplam Beğeni</span>
                <strong>{d.totalLikesReceived}</strong>
                <small>Aktif fotoğraflarda</small>
              </div>
              <div className="stat-card">
                <span>Toplam Yorum</span>
                <strong>{d.totalCommentsReceived}</strong>
                <small>Görünür yorumlar</small>
              </div>
              <div className="stat-card">
                <span>Toplam Görüntülenme</span>
                <strong>{d.totalViewsReceived}</strong>
                <small>Günlük tekilleştirilmiş</small>
              </div>
            </div>

            <div className="section-heading">
              <h2>Son 30 Günlük Yükleme Aktivitesi</h2>
              <span>{activity.length} AKTİF GÜN</span>
            </div>
            {activity.length === 0 ? (
              <Empty>Son 30 günde yeni fotoğraf yüklenmedi. <Link className="text-link" to="/upload">Fotoğraf yükle ↗</Link></Empty>
            ) : (
              <div className="panel chart-panel">
                <svg className="activity-chart" viewBox={`0 0 ${Math.max(320, activity.length * 42)} 180`} role="img" aria-label="Son 30 günlük yükleme grafiği">
                  {activity.map((point, idx) => {
                    const count = Number(point.uploads || 0);
                    const barHeight = Math.max(8, Math.round((count / maxUploads) * 120));
                    const x = idx * 42 + 12;
                    const y = 140 - barHeight;
                    const label = String(point.date || '').slice(5);
                    return (
                      <g key={String(point.date)}>
                        <rect x={x} y={y} width="26" height={barHeight} className="chart-bar" />
                        <text x={x + 13} y={y - 6} textAnchor="middle" className="chart-value">{count}</text>
                        <text x={x + 13} y="162" textAnchor="middle" className="chart-label">{label}</text>
                      </g>
                    );
                  })}
                </svg>
              </div>
            )}

            <div className="section-heading">
              <h2>En Çok Beğenilen Fotoğrafların</h2>
              <span>İLK 5</span>
            </div>
            {topPhotos.length === 0 ? (
              <Empty>Henüz istatistik oluşturacak aktif fotoğrafın yok.</Empty>
            ) : (
              <div className="v2-list">
                {topPhotos.map(photo => (
                  <article className="v2-row trash-photo-row" key={photo.id}>
                    <div className="trash-thumb">
                      <img src={photo.thumbnailUrl} alt={photo.title} loading="lazy" />
                    </div>
                    <div className="v2-row-body">
                      <Link className="text-link" to={`/photos/${photo.id}`}><strong>{photo.title}</strong></Link>
                      <p className="muted">♥ {photo.likeCount} beğeni · 💬 {photo.commentCount} yorum · 👁 {photo.viewCount} görüntülenme</p>
                    </div>
                    <Link className="text-link" to={`/photos/${photo.id}`}>Detay ↗</Link>
                  </article>
                ))}
              </div>
            )}

            <p className="muted">
              Görüntülenme sayımı IP adresi saklamadan kullanıcı veya oturum özeti başına günde en fazla bir kez kaydedilir.
            </p>
          </>
        )}
      </State>
    </div>
  );
}
