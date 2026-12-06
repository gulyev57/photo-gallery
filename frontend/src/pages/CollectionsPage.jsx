import React, { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { request } from '../api';
import { formatDate } from '../v2Helpers';

export function CollectionsPage({ useLoad, State, Empty, ErrorMessage, PageHeading, list }) {
  const collections = useLoad('/api/collections');
  const [name, setName] = useState('');
  const [renamingId, setRenamingId] = useState(null);
  const [renameText, setRenameText] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function create(e) {
    e.preventDefault();
    if (!name.trim()) return;
    setError(''); setBusy(true);
    try {
      await request('/api/collections', { method: 'POST', body: { name: name.trim() } });
      setName('');
      collections.reload();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function ensureFavorites() {
    setError(''); setBusy(true);
    try {
      await request('/api/collections/favorites', { method: 'POST' });
      collections.reload();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function submitRename(e, id) {
    e.preventDefault();
    setError('');
    try {
      await request(`/api/collections/${id}`, { method: 'PUT', body: { name: renameText.trim() } });
      setRenamingId(null);
      setRenameText('');
      collections.reload();
    } catch (err) {
      setError(err.message);
    }
  }

  async function remove(col) {
    if (!window.confirm(`"${col.name}" koleksiyonu silinsin mi? Kaydedilmiş fotoğrafların asılları silinmez.`)) return;
    setError('');
    try {
      await request(`/api/collections/${col.id}`, { method: 'DELETE' });
      collections.reload();
    } catch (err) {
      setError(err.message);
    }
  }

  const items = list(collections.data);

  return (
    <div className="page">
      <PageHeading
        eyebrow="KİŞİSEL KÜRATÖRLÜK"
        title="Koleksiyonların."
        action={<button className="button small" disabled={busy} onClick={ensureFavorites}>★ Favoriler koleksiyonu hazırla</button>}
      >
        Koleksiyonlar mevcut fotoğraflara özel referans listeleridir; albümlerden farklı olarak fotoğraf sahipliğini değiştirmez ve depolamayı kopyalamaz.
      </PageHeading>
      <form className="inline-form panel" onSubmit={create}>
        <label>
          Yeni koleksiyon adı
          <input value={name} onChange={e => setName(e.target.value)} maxLength="100" required placeholder="Örn: Mimari İlhamlar" />
        </label>
        <button className="button small" disabled={busy}>Koleksiyon oluştur</button>
      </form>
      <ErrorMessage message={error} />
      <State value={collections}>
        {items.length === 0 ? (
          <Empty>Henüz koleksiyonun yok. Yukarıdan yeni bir koleksiyon oluşturabilir veya fotoğraf detayından kaydedebilirsin.</Empty>
        ) : (
          <div className="album-grid">
            {items.map(col => (
              <div className="album-card collection-card" key={col.id}>
                <span className="album-icon">★</span>
                {renamingId === col.id ? (
                  <form className="form" onSubmit={e => submitRename(e, col.id)}>
                    <input value={renameText} onChange={e => setRenameText(e.target.value)} maxLength="100" required />
                    <div className="actions compact">
                      <button className="button small">Kaydet</button>
                      <button type="button" className="link" onClick={() => setRenamingId(null)}>Vazgeç</button>
                    </div>
                  </form>
                ) : (
                  <>
                    <Link to={`/collections/${col.id}`}>
                      <strong>{col.name}</strong>
                    </Link>
                    <small>Özel koleksiyon · {formatDate(col.updatedAt || col.createdAt)}</small>
                    <div className="actions compact">
                      <Link className="text-link" to={`/collections/${col.id}`}>Aç ↗</Link>
                      <button className="link" onClick={() => { setRenamingId(col.id); setRenameText(col.name); }}>Adını değiştir</button>
                      <button className="link danger" onClick={() => remove(col)}>Sil</button>
                    </div>
                  </>
                )}
              </div>
            ))}
          </div>
        )}
      </State>
    </div>
  );
}

export function CollectionDetailPage({ useLoad, State, Empty, ErrorMessage, PageHeading, list }) {
  const { id } = useParams();
  const navigate = useNavigate();
  const collections = useLoad('/api/collections');
  const items = useLoad(`/api/collections/${id}/items`);
  const [error, setError] = useState('');

  const current = list(collections.data).find(c => String(c.id) === String(id));

  async function removePhoto(photoId) {
    setError('');
    try {
      await request(`/api/collections/${id}/photos/${photoId}`, { method: 'DELETE' });
      items.reload();
    } catch (err) {
      setError(err.message);
    }
  }

  async function deleteCollection() {
    if (!window.confirm('Bu koleksiyon silinsin mi? Orijinal fotoğraflar etkilenmez.')) return;
    try {
      await request(`/api/collections/${id}`, { method: 'DELETE' });
      navigate('/collections');
    } catch (err) {
      setError(err.message);
    }
  }

  const photos = list(items.data);

  return (
    <div className="page">
      <Link className="back" to="/collections">← Koleksiyonlara dön</Link>
      <PageHeading
        eyebrow="ÖZEL KOLEKSİYON"
        title={current?.name || `Koleksiyon #${id}`}
        action={<button className="link danger" onClick={deleteCollection}>Koleksiyonu sil</button>}
      >
        Silinen veya özel yapılan fotoğraflar yeni gizlilik durumuna uygun olarak otomatik gizlenir.
      </PageHeading>
      <ErrorMessage message={error} />
      <State value={items}>
        {photos.length === 0 ? (
          <Empty>Bu koleksiyonda erişilebilir fotoğraf yok.</Empty>
        ) : (
          <div className="photo-grid">
            {photos.map(photo => (
              <div className="photo-card" key={photo.id}>
                <Link to={`/photos/${photo.id}`}>
                  <div className="image-frame">
                    <img src={photo.thumbnailUrl || photo.imageUrl} alt={photo.title} loading="lazy" />
                  </div>
                  <div className="card-line">
                    <strong>{photo.title}</strong>
                    <span>↗</span>
                  </div>
                </Link>
                <div className="card-meta-row">
                  <small>@{photo.ownerUsername}</small>
                  <button className="link danger" onClick={() => removePhoto(photo.id)}>Çıkar</button>
                </div>
              </div>
            ))}
          </div>
        )}
      </State>
    </div>
  );
}
