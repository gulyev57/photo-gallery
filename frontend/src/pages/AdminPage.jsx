import React, { useState } from 'react';
import { request } from '../api';
import { formatDate } from '../v2Helpers';

export function AdminPage({ user, useLoad, State, Empty, ErrorMessage, PageHeading, list }) {
  const [tab, setTab] = useState('dashboard');
  const [userQuery, setUserQuery] = useState('');
  const [photoQuery, setPhotoQuery] = useState('');
  const [categoryName, setCategoryName] = useState('');
  const [categoryReason, setCategoryReason] = useState('');
  const [feedback, setFeedback] = useState('');
  const [error, setError] = useState('');

  const dashboard = useLoad('/api/admin/dashboard');
  const users = useLoad(`/api/admin/users?q=${encodeURIComponent(userQuery)}`);
  const photos = useLoad(`/api/admin/photos?q=${encodeURIComponent(photoQuery)}`);
  const comments = useLoad('/api/admin/comments');
  const categories = useLoad('/api/categories');
  const audit = useLoad('/api/admin/audit');

  if (user?.role !== 'ADMIN') {
    return (
      <div className="page narrow">
        <PageHeading eyebrow="YETKİSİZ ERİŞİM" title="Yönetici yetkisi gerekli.">
          Bu alana yalnızca yetkili yöneticiler erişebilir. Tüm yetki kontrolleri sunucu tarafında uygulanır.
        </PageHeading>
      </div>
    );
  }

  async function toggleSuspend(target) {
    const next = !Boolean(target.suspended);
    const reason = window.prompt(next ? `@${target.username} hesabını askıya alma nedeni:` : `@${target.username} hesabını yeniden etkinleştirme nedeni:`);
    if (!reason || !reason.trim()) return;
    setError(''); setFeedback('');
    try {
      await request(`/api/admin/users/${target.id}/suspension`, { method: 'PATCH', body: { suspended: next, reason: reason.trim() } });
      setFeedback(`@${target.username} durumu güncellendi.`);
      users.reload(); dashboard.reload(); audit.reload();
    } catch (err) { setError(err.message); }
  }

  async function togglePhoto(photo) {
    const next = !Boolean(photo.hidden);
    const reason = window.prompt(next ? `"${photo.title}" fotoğrafını gizleme nedeni:` : `"${photo.title}" fotoğrafını tekrar görünür yapma nedeni:`);
    if (!reason || !reason.trim()) return;
    setError(''); setFeedback('');
    try {
      await request(`/api/admin/photos/${photo.id}/moderation`, { method: 'PATCH', body: { hidden: next, reason: reason.trim() } });
      setFeedback('Fotoğraf moderasyon durumu güncellendi.');
      photos.reload(); dashboard.reload(); audit.reload();
    } catch (err) { setError(err.message); }
  }

  async function toggleComment(comment) {
    const next = !Boolean(comment.hidden);
    const reason = window.prompt(next ? 'Yorumu gizleme nedeni:' : 'Yorumu tekrar görünür yapma nedeni:');
    if (!reason || !reason.trim()) return;
    setError(''); setFeedback('');
    try {
      await request(`/api/admin/comments/${comment.id}/moderation`, { method: 'PATCH', body: { hidden: next, reason: reason.trim() } });
      setFeedback('Yorum moderasyon durumu güncellendi.');
      comments.reload(); dashboard.reload(); audit.reload();
    } catch (err) { setError(err.message); }
  }

  async function createCategory(e) {
    e.preventDefault();
    setError(''); setFeedback('');
    try {
      await request('/api/admin/categories', { method: 'POST', body: { name: categoryName.trim(), reason: categoryReason.trim() } });
      setCategoryName(''); setCategoryReason('');
      setFeedback('Kategori eklendi.');
      categories.reload(); dashboard.reload(); audit.reload();
    } catch (err) { setError(err.message); }
  }

  async function renameCategory(cat) {
    const newName = window.prompt(`"${cat.name}" için yeni kategori adı:`, cat.name);
    if (!newName || !newName.trim()) return;
    const reason = window.prompt('Değişiklik nedeni:');
    if (!reason || !reason.trim()) return;
    setError(''); setFeedback('');
    try {
      await request(`/api/admin/categories/${cat.id}`, { method: 'PUT', body: { name: newName.trim(), reason: reason.trim() } });
      setFeedback('Kategori güncellendi.');
      categories.reload(); audit.reload();
    } catch (err) { setError(err.message); }
  }

  async function deleteCategory(cat) {
    const reason = window.prompt(`"${cat.name}" kategorisini silme nedeni (fotoğrafların kategorisi boşaltılır):`);
    if (!reason || !reason.trim()) return;
    setError(''); setFeedback('');
    try {
      await request(`/api/admin/categories/${cat.id}?reason=${encodeURIComponent(reason.trim())}`, { method: 'DELETE' });
      setFeedback('Kategori silindi.');
      categories.reload(); dashboard.reload(); audit.reload();
    } catch (err) { setError(err.message); }
  }

  return (
    <div className="page">
      <PageHeading eyebrow="YÖNETİM VE MODERASYON" title="Yönetim Paneli.">
        Geri alınabilir moderasyon, hesap askıya alma, kategori yönetimi ve denetim kayıtları. Özel albüm içerikleri yöneticilere açılmaz.
      </PageHeading>
      <div className="tabs">
        {[
          ['dashboard', 'Özet'],
          ['users', 'Kullanıcılar'],
          ['photos', 'Fotoğraflar'],
          ['comments', 'Yorumlar'],
          ['categories', 'Kategoriler'],
          ['audit', 'Denetim Kayıtları']
        ].map(([key, label]) => (
          <button key={key} className={tab === key ? 'active' : ''} onClick={() => setTab(key)}>{label}</button>
        ))}
      </div>
      <ErrorMessage message={error} />
      {feedback && <p className="notice" role="status">{feedback}</p>}

      {tab === 'dashboard' && (
        <State value={dashboard}>
          {dashboard.data && (
            <div className="stat-grid">
              <div className="stat-card"><span>Kullanıcı</span><strong>{dashboard.data.users}</strong><small>{dashboard.data.suspendedUsers} askıda</small></div>
              <div className="stat-card"><span>Aktif Fotoğraf</span><strong>{dashboard.data.photos}</strong><small>{dashboard.data.hiddenPhotos} moderasyonda gizli</small></div>
              <div className="stat-card"><span>Görünür Yorum</span><strong>{dashboard.data.comments}</strong><small>Aktif yorumlar</small></div>
              <div className="stat-card"><span>Kategori</span><strong>{dashboard.data.categories}</strong><small>Toplam kategori</small></div>
            </div>
          )}
        </State>
      )}

      {tab === 'users' && (
        <div className="admin-section">
          <input value={userQuery} onChange={e => setUserQuery(e.target.value)} placeholder="Kullanıcı adına göre ara…" />
          <State value={users}>
            <div className="v2-list">
              {list(users.data).map(u => (
                <article className="v2-row" key={u.id}>
                  <div>
                    <strong>@{u.username}</strong> <span className="eyebrow">{u.role}</span>
                    <p className="muted">{u.suspended ? 'Askıya alınmış' : 'Aktif hesap'}</p>
                  </div>
                  {u.role !== 'ADMIN' && (
                    <button className={`button small ${u.suspended ? '' : 'danger-btn'}`} onClick={() => toggleSuspend(u)}>
                      {u.suspended ? 'Yeniden etkinleştir' : 'Askıya al'}
                    </button>
                  )}
                </article>
              ))}
            </div>
          </State>
        </div>
      )}

      {tab === 'photos' && (
        <div className="admin-section">
          <input value={photoQuery} onChange={e => setPhotoQuery(e.target.value)} placeholder="Herkese açık fotoğraf başlığı ara…" />
          <State value={photos}>
            {list(photos.data).length === 0 ? <Empty>Eşleşen herkese açık fotoğraf yok.</Empty> : (
              <div className="v2-list">
                {list(photos.data).map(p => (
                  <article className="v2-row" key={p.id}>
                    <div>
                      <strong>#{p.id} {p.title}</strong>
                      <p className="muted">@{p.ownerUsername} · {p.hidden ? 'Moderasyonda gizli' : 'Görünür'}</p>
                    </div>
                    <button className="button small" onClick={() => togglePhoto(p)}>
                      {p.hidden ? 'Görünür yap' : 'Gizle'}
                    </button>
                  </article>
                ))}
              </div>
            )}
          </State>
        </div>
      )}

      {tab === 'comments' && (
        <div className="admin-section">
          <State value={comments}>
            {list(comments.data).length === 0 ? <Empty>Listelenecek yorum yok.</Empty> : (
              <div className="v2-list">
                {list(comments.data).map(c => (
                  <article className="v2-row" key={c.id}>
                    <div>
                      <strong>@{c.username} · Fotoğraf #{c.photoId}</strong>
                      <p>{c.content}</p>
                      <small className="muted">{c.hidden ? 'Moderasyonda gizli' : 'Görünür'}</small>
                    </div>
                    <button className="button small" onClick={() => toggleComment(c)}>
                      {c.hidden ? 'Görünür yap' : 'Gizle'}
                    </button>
                  </article>
                ))}
              </div>
            )}
          </State>
        </div>
      )}

      {tab === 'categories' && (
        <div className="admin-section">
          <form className="form panel" onSubmit={createCategory}>
            <div className="form-row">
              <label>Yeni kategori adı<input value={categoryName} onChange={e => setCategoryName(e.target.value)} maxLength="250" required /></label>
              <label>Denetim nedeni<input value={categoryReason} onChange={e => setCategoryReason(e.target.value)} maxLength="500" required placeholder="Örn: Sokak fotoğrafçılığı kategorisi eklendi" /></label>
            </div>
            <button className="button small">Kategori oluştur</button>
          </form>
          <State value={categories}>
            <div className="v2-list">
              {list(categories.data).map(cat => (
                <article className="v2-row" key={cat.id}>
                  <strong>{cat.name}</strong>
                  <div className="actions compact">
                    <button className="link" onClick={() => renameCategory(cat)}>Yeniden adlandır</button>
                    <button className="link danger" onClick={() => deleteCategory(cat)}>Sil</button>
                  </div>
                </article>
              ))}
            </div>
          </State>
        </div>
      )}

      {tab === 'audit' && (
        <div className="admin-section">
          <State value={audit}>
            {list(audit.data).length === 0 ? <Empty>Henüz moderasyon kaydı bulunmuyor.</Empty> : (
              <div className="v2-list">
                {list(audit.data).map(entry => (
                  <article className="v2-row" key={entry.id}>
                    <div>
                      <span className="eyebrow">{entry.action} · {entry.targetType} #{entry.targetId}</span>
                      <p>{entry.reason}</p>
                      <small className="muted">Yönetici: @{entry.administrator} · {formatDate(entry.createdAt)}</small>
                    </div>
                  </article>
                ))}
              </div>
            )}
          </State>
        </div>
      )}
    </div>
  );
}
