import React, { useState } from 'react';
import { request } from '../api';
import { formatDate } from '../v2Helpers';

export function TrashPage({ user, useLoad, State, Empty, ErrorMessage, PageHeading, list }) {
  const trash = useLoad('/api/trash');
  const activeAlbums = useLoad(`/api/albums?username=${encodeURIComponent(user.username)}`);
  const [destinations, setDestinations] = useState({});
  const [feedback, setFeedback] = useState('');
  const [error, setError] = useState('');
  const [busyKey, setBusyKey] = useState('');

  async function restoreAlbum(item) {
    if (!window.confirm(`"${item.title}" albümü geri yüklensin mi?`)) return;
    setError(''); setFeedback(''); setBusyKey(`album-${item.id}`);
    try {
      await request(`/api/trash/albums/${item.id}/restore`, { method: 'POST' });
      setFeedback(`"${item.title}" albümü geri yüklendi.`);
      trash.reload();
      activeAlbums.reload();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyKey('');
    }
  }

  async function restorePhoto(item) {
    const dest = destinations[item.id] || '';
    if (!window.confirm(`"${item.title}" fotoğrafı geri yüklensin mi?`)) return;
    setError(''); setFeedback(''); setBusyKey(`photo-${item.id}`);
    try {
      const suffix = dest ? `?destinationAlbumId=${encodeURIComponent(dest)}` : '';
      await request(`/api/trash/photos/${item.id}/restore${suffix}`, { method: 'POST' });
      setFeedback(`"${item.title}" fotoğrafı geri yüklendi.`);
      trash.reload();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyKey('');
    }
  }

  const albums = trash.data?.albums || [];
  const photos = trash.data?.photos || [];
  const retentionDays = trash.data?.retentionDays ?? 10;
  const activeList = list(activeAlbums.data);

  return (
    <div className="page">
      <PageHeading eyebrow="YAŞAM DÖNGÜSÜ / ÇÖP KUTUSU" title="Çöp Kutusu.">
        Silinen albüm ve fotoğraflar {retentionDays} gün boyunca burada saklanır; süre dolduğunda kalıcı olarak temizlenir.
      </PageHeading>
      <ErrorMessage message={error} />
      {feedback && <p className="notice" role="status">{feedback}</p>}
      <State value={trash}>
        <div className="section-heading">
          <h2>Silinen Albümler</h2>
          <span>{albums.length} ÖĞE</span>
        </div>
        {albums.length === 0 ? (
          <Empty>Çöp kutusunda silinen albüm yok.</Empty>
        ) : (
          <div className="v2-list">
            {albums.map(item => (
              <article className="v2-row" key={item.id}>
                <div>
                  <strong>{item.title}</strong>
                  <p className="muted">
                    Silinme: {formatDate(item.deletedAt)} · Planlanan kalıcı silme: {formatDate(item.expectedPermanentDeletionAt)} ({item.daysRemaining} gün kaldı)
                  </p>
                  {item.purgeLocked && <p className="error">Kalıcı temizlik başlatıldığı için geri yüklenemez.</p>}
                </div>
                <button
                  className="button small"
                  disabled={item.purgeLocked || busyKey === `album-${item.id}`}
                  onClick={() => restoreAlbum(item)}
                >
                  {busyKey === `album-${item.id}` ? 'Yükleniyor…' : 'Albümü geri yükle'}
                </button>
              </article>
            ))}
          </div>
        )}

        <div className="section-heading">
          <h2>Silinen Fotoğraflar</h2>
          <span>{photos.length} ÖĞE</span>
        </div>
        {photos.length === 0 ? (
          <Empty>Çöp kutusunda silinen fotoğraf yok.</Empty>
        ) : (
          <div className="v2-list">
            {photos.map(item => (
              <article className="v2-row trash-photo-row" key={item.id}>
                <div className="trash-thumb">
                  <img src={item.thumbnailUrl} alt={item.title} loading="lazy" />
                </div>
                <div className="v2-row-body">
                  <strong>{item.title}</strong>
                  <p className="muted">
                    Silinme: {formatDate(item.deletedAt)} · Planlanan kalıcı silme: {formatDate(item.expectedPermanentDeletionAt)} ({item.daysRemaining} gün kaldı)
                  </p>
                  <label className="inline-select">
                    <span>Hedef albüm (orijinal albüm silindiyse seçin):</span>
                    <select
                      value={destinations[item.id] || ''}
                      disabled={item.purgeLocked}
                      onChange={e => setDestinations(prev => ({ ...prev, [item.id]: e.target.value }))}
                    >
                      <option value="">Orijinal albüme geri yükle</option>
                      {activeList.map(a => <option key={a.id} value={a.id}>{a.name}</option>)}
                    </select>
                  </label>
                  {item.purgeLocked && <p className="error">Kalıcı temizlik başlatıldığı için geri yüklenemez.</p>}
                </div>
                <button
                  className="button small"
                  disabled={item.purgeLocked || busyKey === `photo-${item.id}`}
                  onClick={() => restorePhoto(item)}
                >
                  {busyKey === `photo-${item.id}` ? 'Yükleniyor…' : 'Fotoğrafı geri yükle'}
                </button>
              </article>
            ))}
          </div>
        )}
      </State>
    </div>
  );
}
