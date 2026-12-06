import React from 'react';
import { Link, useSearchParams } from 'react-router-dom';

export function FollowingPage({ useLoad, State, Empty, PageHeading, PhotoGrid, list }) {
  const [params, setParams] = useSearchParams();
  const page = Number(params.get('page') || 0);
  const feed = useLoad(`/api/follows/feed?page=${page}&size=18`);

  function changePage(next) {
    const p = new URLSearchParams(params);
    p.set('page', String(next));
    setParams(p);
  }

  const photos = list(feed.data);

  return (
    <div className="page">
      <PageHeading
        eyebrow="SOSYAL AKIŞ"
        title="Takip Ettiklerin."
        action={<Link className="text-link" to="/photographers">Fotoğrafçıları keşfet →</Link>}
      >
        Takip ettiğin fotoğrafçıların herkese açık son kareleri.
      </PageHeading>
      <State value={feed}>
        {photos.length === 0 && page === 0 ? (
          <Empty>
            Akışında henüz fotoğraf yok. <Link className="text-link" to="/photographers">Fotoğrafçıları takip ederek</Link> başlayabilirsin.
          </Empty>
        ) : (
          <>
            <PhotoGrid photos={photos} />
            <div className="pagination">
              <button disabled={page === 0} onClick={() => changePage(page - 1)}>← Önceki</button>
              <span>Sayfa {page + 1}</span>
              <button disabled={feed.data?.last || photos.length === 0} onClick={() => changePage(page + 1)}>Sonraki →</button>
            </div>
          </>
        )}
      </State>
    </div>
  );
}
