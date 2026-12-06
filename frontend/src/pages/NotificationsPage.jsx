import React, { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { request } from '../api';
import { formatDate, notificationText } from '../v2Helpers';

export function NotificationsPage({ useLoad, State, Empty, ErrorMessage, PageHeading, list, onUnreadChange }) {
  const [params, setParams] = useSearchParams();
  const page = Number(params.get('page') || 0);
  const notifications = useLoad(`/api/notifications?page=${page}`);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function markRead(id) {
    setError('');
    try {
      await request(`/api/notifications/${id}/read`, { method: 'POST' });
      notifications.reload();
      if (onUnreadChange) onUnreadChange();
    } catch (err) {
      setError(err.message);
    }
  }

  async function markAllRead() {
    setError(''); setBusy(true);
    try {
      await request('/api/notifications/read-all', { method: 'POST' });
      notifications.reload();
      if (onUnreadChange) onUnreadChange();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  function changePage(next) {
    const p = new URLSearchParams(params);
    p.set('page', String(next));
    setParams(p);
  }

  const items = list(notifications.data);

  return (
    <div className="page narrow">
      <PageHeading
        eyebrow="BİLDİRİM MERKEZİ"
        title="Bildirimler."
        action={
          <button className="button small" disabled={busy} onClick={markAllRead}>
            Tümünü okundu işaretle
          </button>
        }
      >
        Yeni takipçiler, beğeniler, yorumlar ve iletişim istekleri burada toplanır.
      </PageHeading>
      <ErrorMessage message={error} />
      <State value={notifications}>
        {items.length === 0 ? (
          <Empty>Henüz bildirimin yok.</Empty>
        ) : (
          <div className="v2-list">
            {items.map(item => (
              <article className={`v2-row notification-row ${item.read ? 'is-read' : 'is-unread'}`} key={item.id}>
                <div>
                  <span className="eyebrow">{item.read ? 'OKUNDU' : 'YENİ'}</span>
                  <p className="notification-text">{notificationText(item)}</p>
                  <small className="muted">{formatDate(item.createdAt)}</small>
                </div>
                <div className="actions compact">
                  {item.available && item.url ? (
                    <Link
                      className="text-link"
                      to={item.url}
                      onClick={() => { if (!item.read) markRead(item.id); }}
                    >
                      Görüntüle ↗
                    </Link>
                  ) : (
                    <span className="muted">İçerik erişilemez</span>
                  )}
                  {!item.read && (
                    <button className="link" onClick={() => markRead(item.id)}>Okundu</button>
                  )}
                </div>
              </article>
            ))}
          </div>
        )}
        <div className="pagination">
          <button disabled={page === 0} onClick={() => changePage(page - 1)}>← Önceki</button>
          <span>Sayfa {page + 1}</span>
          <button disabled={items.length < 50} onClick={() => changePage(page + 1)}>Sonraki →</button>
        </div>
      </State>
    </div>
  );
}
