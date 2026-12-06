import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Link, NavLink, Route, Routes, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import 'leaflet/dist/leaflet.css';
import { request } from './api';
import { BatchUpload } from './BatchUpload';
import { LocationPicker } from './components/LocationPicker';
import { AdminPage } from './pages/AdminPage';
import { AnalyticsPage } from './pages/AnalyticsPage';
import { CollectionDetailPage, CollectionsPage } from './pages/CollectionsPage';
import { ExploreMapPage } from './pages/ExploreMapPage';
import { FollowingPage } from './pages/FollowingPage';
import { NotificationsPage } from './pages/NotificationsPage';
import { TrashPage } from './pages/TrashPage';
import { resolveTheme } from './theme';
import { exifSummaryItems, validateCoords } from './v2Helpers';
import './style.css';

const Auth = createContext(null);
const list = value => Array.isArray(value) ? value : value?.content ?? [];
const formObject = form => Object.fromEntries(new FormData(form));
const url = value => encodeURIComponent(value);

function App() {
  const location = useLocation();
  const [user, setUser] = useState(null);
  const [ready, setReady] = useState(false);
  const [unread, setUnread] = useState(0);
  const [theme, setTheme] = useState(() => {
    try { return localStorage.getItem('photogallery-theme') || 'system'; } catch { return 'system'; }
  });

  useEffect(() => {
    const media = window.matchMedia('(prefers-color-scheme: dark)');
    const apply = () => { document.documentElement.dataset.theme = resolveTheme(theme, media.matches); };
    apply();
    media.addEventListener('change', apply);
    try { localStorage.setItem('photogallery-theme', theme); } catch { /* session fallback */ }
    return () => media.removeEventListener('change', apply);
  }, [theme]);

  const refreshUnread = useCallback(async () => {
    try {
      const res = await request('/api/notifications/unread-count');
      setUnread(Number(res?.unread || 0));
    } catch {
      setUnread(0);
    }
  }, []);

  const refresh = useCallback(async () => {
    try {
      const me = await request('/api/auth/me');
      setUser(me);
    } catch {
      setUser(null);
      setUnread(0);
    } finally {
      setReady(true);
    }
  }, []);

  useEffect(() => { refresh(); }, [refresh]);

  useEffect(() => {
    if (!user) return;
    refreshUnread();
    const timer = setInterval(refreshUnread, 30000);
    return () => clearInterval(timer);
  }, [user, location.pathname, refreshUnread]);

  async function logout() {
    try {
      await request('/api/auth/logout', { method: 'POST' });
      setUser(null);
      setUnread(0);
    } catch (e) {
      alert(e.message);
    }
  }

  const shared = { useLoad, State, Empty, ErrorMessage, PageHeading, PhotoGrid, list };

  return (
    <Auth.Provider value={{ user, refresh, ready, unread, refreshUnread }}>
      <header className="header">
        <Link className="brand" to="/">PHOTO<span>GALLERY</span><i>.</i></Link>
        <nav aria-label="Ana menü">
          <NavLink to="/explore">Keşfet</NavLink>
          <NavLink to="/map">Harita</NavLink>
          <NavLink to="/photographers">Fotoğrafçılar</NavLink>
          {user ? (
            <>
              <NavLink to="/following">Takip Akışı</NavLink>
              <NavLink to="/collections">Koleksiyonlar</NavLink>
              <NavLink to="/dashboard">Albümlerim</NavLink>
              <NavLink to="/upload">Yükle</NavLink>
              <NavLink to="/trash">Çöp</NavLink>
              <NavLink to="/analytics">Analitik</NavLink>
              <NavLink to="/notifications" className="notif-link" aria-label={`Bildirimler (${unread} okunmamış)`}>
                🔔{unread > 0 && <span className="notif-badge">{unread > 99 ? '99+' : unread}</span>}
              </NavLink>
              {user.role === 'ADMIN' && <NavLink to="/admin">Yönetim</NavLink>}
              <button className="link" onClick={logout}>Çıkış</button>
            </>
          ) : (
            <>
              <NavLink to="/login">Giriş</NavLink>
              <Link className="button small" to="/register">Katıl</Link>
            </>
          )}
          <label className="theme-control">
            Tema
            <select aria-label="Tema" value={theme} onChange={e => setTheme(e.target.value)}>
              <option value="system">Sistem</option>
              <option value="light">Açık</option>
              <option value="dark">Koyu</option>
            </select>
          </label>
        </nav>
      </header>
      <main>
        <Routes>
          <Route path="/" element={<Home />} />
          <Route path="/explore" element={<Explore />} />
          <Route path="/map" element={<ExploreMapPage {...shared} />} />
          <Route path="/photographers" element={<Photographers />} />
          <Route path="/following" element={<RequireAuth><FollowingPage {...shared} /></RequireAuth>} />
          <Route path="/collections" element={<RequireAuth><CollectionsPage {...shared} /></RequireAuth>} />
          <Route path="/collections/:id" element={<RequireAuth><CollectionDetailPage {...shared} /></RequireAuth>} />
          <Route path="/notifications" element={<RequireAuth><NotificationsPage {...shared} onUnreadChange={refreshUnread} /></RequireAuth>} />
          <Route path="/trash" element={<RequireAuth>{user && <TrashPage user={user} {...shared} />}</RequireAuth>} />
          <Route path="/analytics" element={<RequireAuth><AnalyticsPage {...shared} /></RequireAuth>} />
          <Route path="/admin" element={<RequireAuth>{user && <AdminPage user={user} {...shared} />}</RequireAuth>} />
          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Register />} />
          <Route path="/users/:username" element={<Profile />} />
          <Route path="/dashboard" element={<Dashboard />} />
          <Route path="/profile/edit" element={<EditProfile />} />
          <Route path="/albums/:id" element={<Album />} />
          <Route path="/upload" element={<Upload />} />
          <Route path="/photos/:id" element={<Photo />} />
          <Route path="/photos/:id/edit" element={<EditPhoto />} />
          <Route path="/contacts" element={<Contacts />} />
          <Route path="*" element={<div className="page"><h1>Sayfa bulunamadı</h1><Link to="/">Ana sayfaya dön</Link></div>} />
        </Routes>
      </main>
      <footer>
        <span>PHOTO GALLERY <i>✳</i></span>
        <span>Görmeye değer hikâyeler için.</span>
        <div className="footer-links">
          <Link to="/explore">Keşfet ↗</Link>
          <Link to="/map">Harita ↗</Link>
        </div>
      </footer>
    </Auth.Provider>
  );
}

function useLoad(path) {
  const [state, setState] = useState({ loading: Boolean(path), data: null, error: '' });
  const [version, setVersion] = useState(0);
  useEffect(() => {
    if (!path) {
      setState({ loading: false, data: null, error: '' });
      return;
    }
    let active = true;
    setState({ loading: true, data: null, error: '' });
    request(path)
      .then(data => active && setState({ loading: false, data, error: '' }))
      .catch(e => active && setState({ loading: false, data: null, error: e.message }));
    return () => { active = false; };
  }, [path, version]);
  return { ...state, reload: () => setVersion(v => v + 1) };
}

function State({ value, children }) {
  if (value.loading) return <p className="notice">Yükleniyor…</p>;
  if (value.error) return <p className="notice error" role="alert">{value.error}</p>;
  return children;
}
function Empty({ children }) { return <p className="empty">{children}</p>; }
function ErrorMessage({ message }) { return message && <p className="error" role="alert">{message}</p>; }
function RequireAuth({ children }) {
  const { user, ready } = useContext(Auth);
  if (!ready) return <p className="notice">Yükleniyor…</p>;
  return user ? children : <div className="page"><h1>Giriş yapmalısın.</h1><Link className="button" to="/login">Giriş yap</Link></div>;
}
function PageHeading({ eyebrow, title, children, action }) {
  return <div className="page-heading"><div><div className="eyebrow">{eyebrow}</div><h1>{title}</h1>{children && <p>{children}</p>}</div>{action}</div>;
}
function PhotoGrid({ photos }) {
  if (!photos.length) return <Empty>Henüz gösterilecek fotoğraf yok.</Empty>;
  return (
    <div className="photo-grid">
      {photos.map(photo => (
        <Link className="photo-card" to={`/photos/${photo.id}`} key={photo.id}>
          <div className="image-frame">
            {photo.thumbnailUrl || photo.imageUrl ? <img src={photo.thumbnailUrl || photo.imageUrl} alt={photo.title || 'Fotoğraf'} loading="lazy" /> : <div className="image-missing">Fotoğraf</div>}
          </div>
          <div className="card-line"><strong>{photo.title}</strong><span>↗</span></div>
          <small>{photo.ownerUsername && `@${photo.ownerUsername}`}</small>
        </Link>
      ))}
    </div>
  );
}
function AlbumCards({ albums }) {
  if (!albums.length) return <Empty>Henüz albüm yok.</Empty>;
  return (
    <div className="album-grid">
      {albums.map(a => (
        <Link className="album-card" to={`/albums/${a.id}`} key={a.id}>
          <span className="album-icon">▧</span>
          <strong>{a.name}</strong>
          <small>{a.private ? 'Özel' : 'Herkese açık'} {a.master && '· Ana albüm'}</small>
          <span className="arrow">↗</span>
        </Link>
      ))}
    </div>
  );
}

function Home() {
  const latest = useLoad('/api/photos?page=0&size=6');
  return (
    <>
      <section className="hero">
        <div className="hero-text">
          <span className="eyebrow">FOTOĞRAFÇILIK TOPLULUĞU / 01</span>
          <h1>Her karede<br /><em>bir hikâye.</em></h1>
          <p>Gördüklerini paylaş, yeni bakış açıları keşfet ve fotoğrafın etrafında bir araya gel.</p>
          <div className="actions">
            <Link className="button" to="/explore">Galeriyi keşfet <span>↗</span></Link>
            <Link className="text-link" to="/map">Haritada keşfet →</Link>
          </div>
        </div>
        <div className="hero-art" aria-hidden="true">
          <div className="sun" /><div className="mountain one" /><div className="mountain two" />
          <span>BAKIŞ AÇINI PAYLAŞ<br />PHOTO GALLERY — 2026</span>
        </div>
        <div className="hero-index">01 / 03 <span>↓</span></div>
      </section>
      <section className="page home-section">
        <PageHeading eyebrow="İLHAM AL" title="Son kareler" action={<Link className="text-link" to="/explore">Tümünü gör →</Link>}>
          Topluluğun paylaştığı en yeni fotoğraflar.
        </PageHeading>
        <State value={latest}><PhotoGrid photos={list(latest.data)} /></State>
      </section>
      <section className="cta">
        <div><div className="eyebrow">SENİN HİKÂYEN</div><h2>Bir sonraki kare<br /><em>senden gelsin.</em></h2></div>
        <Link to="/register" className="button light">Hemen başla ↗</Link>
      </section>
    </>
  );
}

function Explore() {
  const [params, setParams] = useSearchParams();
  const query = params.toString();
  const photos = useLoad(`/api/photos?${query}`);
  const categories = useLoad('/api/categories');
  const page = Number(params.get('page') || 0);
  function search(e) {
    e.preventDefault();
    const f = formObject(e.currentTarget);
    const p = new URLSearchParams();
    Object.entries(f).forEach(([k, v]) => { if (v.trim()) p.set(k, v.trim()); });
    setParams(p);
  }
  function changePage(next) {
    const p = new URLSearchParams(params);
    p.set('page', String(next));
    setParams(p);
  }
  return (
    <div className="page">
      <PageHeading eyebrow="KEŞFET / GALERİ" title="Dünyaya başka bir gözle bak." action={<Link className="text-link" to="/map">Keşfet Haritası ↗</Link>}>
        Fotoğraflar, yerler ve hikâyeler arasında gezin.
      </PageHeading>
      <form className="filter-bar" onSubmit={search}>
        <label><span className="sr-only">Ara</span><input name="search" defaultValue={params.get('search') || ''} placeholder="Başlık veya açıklama ara" /></label>
        <label><span className="sr-only">Kategori</span><select name="category" defaultValue={params.get('category') || ''}><option value="">Tüm kategoriler</option>{list(categories.data).map(c => <option key={c.id} value={c.id}>{c.name}</option>)}</select></label>
        <label><span className="sr-only">Etiket</span><input name="tag" defaultValue={params.get('tag') || ''} placeholder="Etiket" /></label>
        <button className="button">Ara ↗</button>
      </form>
      <State value={photos}>
        <PhotoGrid photos={list(photos.data)} />
        {photos.data && !Array.isArray(photos.data) && (
          <div className="pagination">
            <button disabled={page === 0} onClick={() => changePage(page - 1)}>← Önceki</button>
            <span>Sayfa {page + 1}</span>
            <button disabled={photos.data.last || list(photos.data).length === 0} onClick={() => changePage(page + 1)}>Sonraki →</button>
          </div>
        )}
      </State>
    </div>
  );
}

function AuthForm({ register }) {
  const navigate = useNavigate();
  const { refresh } = useContext(Auth);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function submit(e) {
    e.preventDefault();
    setError(''); setBusy(true);
    try {
      const data = formObject(e.currentTarget);
      await request(register ? '/api/auth/register' : '/api/auth/login', { method: 'POST', body: data });
      if (register) await request('/api/auth/login', { method: 'POST', body: { username: data.username, password: data.password } });
      await refresh();
      navigate('/dashboard');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="auth-layout">
      <div className="auth-aside"><div className="eyebrow">PHOTO GALLERY</div><h1>Gördüğün<br /><em>her şey değerli.</em></h1><p>Fotoğraflarını bir araya getir ve hikâyeni paylaş.</p></div>
      <div className="auth-form">
        <div className="eyebrow">{register ? 'TOPLULUĞA KATIL' : 'TEKRAR HOŞ GELDİN'}</div>
        <h2>{register ? 'Hesap oluştur.' : 'Giriş yap.'}</h2>
        <form className="form" onSubmit={submit}>
          <label>Kullanıcı adı<input name="username" required minLength={register ? 3 : undefined} maxLength="30" autoComplete="username" /></label>
          {register && <label>E-posta<input name="email" type="email" required autoComplete="email" /></label>}
          <label>Şifre<input name="password" type="password" required minLength={register ? 8 : undefined} autoComplete={register ? 'new-password' : 'current-password'} /></label>
          <ErrorMessage message={error} />
          <button className="button" disabled={busy}>{busy ? 'Lütfen bekle…' : register ? 'Hesap oluştur ↗' : 'Giriş yap ↗'}</button>
        </form>
        <p className="muted">{register ? 'Zaten hesabın var mı?' : 'Henüz hesabın yok mu?'} <Link to={register ? '/login' : '/register'}>{register ? 'Giriş yap' : 'Kayıt ol'}</Link></p>
      </div>
    </div>
  );
}
function Login() { return <AuthForm />; }
function Register() { return <AuthForm register />; }

function Photographers() {
  const users = useLoad('/api/users');
  return (
    <div className="page">
      <PageHeading eyebrow="TOPLULUK" title="Fotoğrafçılar.">Yeni gözler, yeni hikâyeler.</PageHeading>
      <State value={users}>
        {list(users.data).length ? (
          <div className="album-grid">
            {list(users.data).map(u => (
              <Link className="person-card" key={u.id} to={`/users/${url(u.username)}`}>
                <span className="avatar">{u.profileImageUrl ? <img src={u.profileImageUrl} alt="" /> : u.username?.slice(0, 1).toUpperCase()}</span>
                <strong>{u.username}</strong>
                <p>{u.bio || 'Portfolyoyu keşfet'}</p>
                <span>Profili gör ↗</span>
              </Link>
            ))}
          </div>
        ) : <Empty>Henüz fotoğrafçı bulunmuyor.</Empty>}
      </State>
    </div>
  );
}

function Profile() {
  const { username } = useParams();
  const profile = useLoad(`/api/users/${url(username)}`);
  const albums = useLoad(`/api/albums?username=${url(username)}`);
  const follows = useLoad(`/api/follows/${url(username)}`);
  const stats = useLoad(`/api/users/${url(username)}/stats`);
  const { user } = useContext(Auth);

  const [peopleTab, setPeopleTab] = useState(null);
  const people = useLoad(peopleTab ? `/api/follows/${url(username)}/${peopleTab}` : null);
  const [message, setMessage] = useState('');
  const [feedback, setFeedback] = useState('');
  const [followBusy, setFollowBusy] = useState(false);

  async function toggleFollow() {
    setFollowBusy(true); setFeedback('');
    try {
      const method = follows.data?.followed ? 'DELETE' : 'POST';
      await request(`/api/follows/${url(username)}`, { method });
      follows.reload();
      stats.reload();
      if (peopleTab) people.reload();
    } catch (err) {
      setFeedback(err.message);
    } finally {
      setFollowBusy(false);
    }
  }

  async function contact(e) {
    e.preventDefault();
    setFeedback('');
    try {
      await request('/api/contacts', { method: 'POST', body: { requesteeId: profile.data.id, message } });
      setMessage('');
      setFeedback('İstek gönderildi.');
    } catch (err) {
      setFeedback(err.message);
    }
  }

  const isOwn = user && user.username.toLowerCase() === username.toLowerCase();

  return (
    <div className="page">
      <State value={profile}>
        <div className="profile-head">
          <span className="avatar large">
            {profile.data?.profileImageUrl ? <img src={profile.data.profileImageUrl} alt="" /> : username.slice(0, 1).toUpperCase()}
          </span>
          <div>
            <div className="eyebrow">FOTOĞRAFÇI</div>
            <h1>{profile.data?.username}</h1>
            <p>{profile.data?.bio || 'Bu fotoğrafçı henüz biyografi eklememiş.'}</p>
            <div className="actions compact">
              {user && !isOwn && (
                <button className="button small" disabled={followBusy} onClick={toggleFollow}>
                  {follows.data?.followed ? 'Takibi bırak' : 'Takip et'}
                </button>
              )}
              <button type="button" className="text-link link" onClick={() => setPeopleTab(peopleTab === 'followers' ? null : 'followers')}>
                {follows.data?.followers ?? 0} Takipçi
              </button>
              <button type="button" className="text-link link" onClick={() => setPeopleTab(peopleTab === 'following' ? null : 'following')}>
                {follows.data?.following ?? 0} Takip edilen
              </button>
              <a className="text-link" href={`/portfolio/${url(username)}`}>Sunucuda oluşturulan portfolyo ↗</a>
            </div>
          </div>
        </div>

        {stats.data && (
          <div className="profile-stats-bar">
            <div><strong>{stats.data.activePhotos}</strong><span>Açık Fotoğraf</span></div>
            <div><strong>{stats.data.activeAlbums}</strong><span>Açık Albüm</span></div>
            <div><strong>{stats.data.likesReceived}</strong><span>Beğeni</span></div>
            <div><strong>{stats.data.commentsReceived}</strong><span>Yorum</span></div>
            <div><strong>{stats.data.viewsReceived}</strong><span>Görüntülenme</span></div>
          </div>
        )}

        {peopleTab && (
          <div className="panel">
            <div className="section-heading compact-heading">
              <h2>{peopleTab === 'followers' ? 'Takipçiler' : 'Takip Edilenler'}</h2>
              <button className="link" onClick={() => setPeopleTab(null)}>Kapat ✕</button>
            </div>
            <State value={people}>
              {list(people.data).length === 0 ? (
                <Empty>Bu listede kimse yok.</Empty>
              ) : (
                <div className="people-chips">
                  {list(people.data).map(person => (
                    <Link className="person-chip" key={person.id} to={`/users/${url(person.username)}`} onClick={() => setPeopleTab(null)}>
                      @{person.username}
                    </Link>
                  ))}
                </div>
              )}
            </State>
          </div>
        )}

        {user && !isOwn && (
          <form className="contact-inline" onSubmit={contact}>
            <label>İletişim isteği<textarea value={message} onChange={e => setMessage(e.target.value)} required maxLength="1000" placeholder="Merhaba, fotoğrafların hakkında konuşmak isterim…" /></label>
            <button className="button small">İstek gönder ↗</button>
            <p role="status">{feedback}</p>
          </form>
        )}
      </State>
      <div className="section-heading"><h2>Albümler</h2><span>SEÇİLİ ÇALIŞMALAR</span></div>
      <State value={albums}><AlbumCards albums={list(albums.data)} /></State>
    </div>
  );
}

function Dashboard() {
  const { user } = useContext(Auth);
  return <RequireAuth>{user && <DashboardContent user={user} />}</RequireAuth>;
}

function DashboardContent({ user }) {
  const albums = useLoad(`/api/albums?username=${url(user.username)}`);
  const [show, setShow] = useState(false);
  const [error, setError] = useState('');
  async function create(e) {
    e.preventDefault();
    const d = formObject(e.currentTarget);
    d.parentId = Number(d.parentId);
    d.private = d.private === 'on';
    try {
      await request('/api/albums', { method: 'POST', body: d });
      setShow(false);
      albums.reload();
    } catch (err) {
      setError(err.message);
    }
  }
  return (
    <div className="page">
      <PageHeading eyebrow="KİŞİSEL ALANIN" title={`Merhaba, ${user.username}.`} action={<Link className="button" to="/upload">Fotoğraf yükle ↗</Link>}>
        Portfolyonu, koleksiyonlarını, çöp kutusunu ve istatistiklerini buradan yönet.
      </PageHeading>
      <div className="dashboard-links">
        <Link to="/profile/edit">Ayarlar / Profili düzenle ↗</Link>
        <Link to="/collections">Koleksiyonlar ↗</Link>
        <Link to="/trash">Çöp Kutusu ↗</Link>
        <Link to="/analytics">Analitik ↗</Link>
        <Link to="/notifications">Bildirimler ↗</Link>
        <Link to="/contacts">İletişim istekleri ↗</Link>
        <Link to={`/users/${url(user.username)}`}>Herkese açık profil ↗</Link>
        {user.role === 'ADMIN' && <Link to="/admin">Yönetim Paneli ↗</Link>}
      </div>
      <div className="section-heading">
        <h2>Albümlerin</h2>
        <button className="text-link link" onClick={() => setShow(!show)}>{show ? 'Vazgeç' : '+ Yeni albüm'}</button>
      </div>
      <State value={albums}>
        {show && (
          <form className="form panel" onSubmit={create}>
            <label>Albüm adı<input name="name" required maxLength="100" /></label>
            <label>Açıklama<textarea name="description" /></label>
            <label>Üst albüm<select name="parentId" required defaultValue=""><option value="" disabled>Seç</option>{list(albums.data).map(a => <option key={a.id} value={a.id}>{a.name}</option>)}</select></label>
            <label className="check"><input type="checkbox" name="private" /> Özel albüm</label>
            <ErrorMessage message={error} />
            <button className="button small">Albüm oluştur</button>
          </form>
        )}
        <AlbumCards albums={list(albums.data)} />
      </State>
    </div>
  );
}

function EditProfile() {
  const { user, refresh } = useContext(Auth);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const navigate = useNavigate();
  async function submit(e) {
    e.preventDefault();
    const data = formObject(e.currentTarget);
    try {
      await request('/api/users/me', { method: 'PUT', body: data });
      await refresh();
      if (data.username !== user.username) {
        alert('Kullanıcı adı değişti. Yeni kullanıcı adınla tekrar giriş yap.');
        navigate('/login');
        return;
      }
      setSuccess('Profil kaydedildi.');
      setError('');
    } catch (err) {
      setError(err.message);
    }
  }
  return (
    <RequireAuth>
      {user && (
        <div className="page narrow">
          <PageHeading eyebrow="AYARLAR" title="Profilini düzenle." />
          <form className="form panel" onSubmit={submit}>
            <label>Kullanıcı adı<input name="username" defaultValue={user.username} required /></label>
            <label>E-posta<input name="email" type="email" defaultValue={user.email} required /></label>
            <label>Biyografi<textarea name="bio" defaultValue={user.bio || ''} /></label>
            <label>Profil görseli URL<input name="profileImageUrl" type="url" defaultValue={user.profileImageUrl || ''} /></label>
            <ErrorMessage message={error} />
            <p role="status">{success}</p>
            <button className="button">Değişiklikleri kaydet</button>
          </form>
        </div>
      )}
    </RequireAuth>
  );
}

function Album() {
  const { id } = useParams();
  const album = useLoad(`/api/albums/${id}`);
  const photos = useLoad(`/api/photos?albumId=${url(id)}`);
  const childAlbums = useLoad(`/api/albums?parentId=${url(id)}${album.data?.ownerUsername ? `&username=${url(album.data.ownerUsername)}` : ''}`);
  const allAlbums = useLoad(album.data?.ownerUsername ? `/api/albums?username=${url(album.data.ownerUsername)}` : null);
  const { user } = useContext(Auth);
  const navigate = useNavigate();
  const [editing, setEditing] = useState(false);
  const [error, setError] = useState('');
  async function update(e) {
    e.preventDefault();
    const data = formObject(e.currentTarget);
    data.parentId = Number(data.parentId) || null;
    data.private = data.private === 'on';
    try {
      await request(`/api/albums/${id}`, { method: 'PUT', body: data });
      setEditing(false);
      album.reload();
    } catch (err) {
      setError(err.message);
    }
  }
  async function remove(mode) {
    if (!window.confirm(mode === 'move' ? 'Fotoğraflar ve alt albümler üst albüme taşınacak. Devam edilsin mi?' : 'Bu albüm ve alt albümleri çöp kutusuna taşınacak. Devam edilsin mi?')) return;
    try {
      await request(`/api/albums/${id}?mode=${mode}`, { method: 'DELETE' });
      navigate('/dashboard');
    } catch (err) {
      setError(err.message);
    }
  }
  const a = album.data?.album || album.data;
  const owner = user && a?.ownerUsername === user.username;
  const children = list(childAlbums.data);
  return (
    <div className="page">
      <State value={album}>
        <Link className="back" to={a?.parentId ? `/albums/${a.parentId}` : '/dashboard'}>← {a?.parentId ? 'Üst albüm' : 'Panele dön'}</Link>
        <PageHeading eyebrow={a?.private ? 'ÖZEL ALBÜM' : 'ALBÜM'} title={a?.name}>{a?.description}</PageHeading>
        {owner && (
          <div className="actions">
            <Link className="button small" to={`/upload?albumId=${id}`}>Fotoğraf yükle ↗</Link>
            <button className="text-link link" onClick={() => setEditing(!editing)}>Albümü düzenle</button>
            {!a?.master && (
              <>
                <button className="text-link link" onClick={() => remove('move')}>İçeriği taşı ve sil</button>
                <button className="text-link link danger" onClick={() => remove('recursive')}>Alt albümlerle sil</button>
              </>
            )}
          </div>
        )}
        <ErrorMessage message={error} />
        {editing && (
          <form className="form panel" onSubmit={update}>
            <label>Ad<input name="name" defaultValue={a.name} required /></label>
            <label>Açıklama<textarea name="description" defaultValue={a.description || ''} /></label>
            <label>Üst albüm<select name="parentId" defaultValue={a.parentId || ''} disabled={a.master}><option value="">{a.master ? 'Ana albüm' : 'Üst albüm seç'}</option>{list(allAlbums.data).filter(item => item.id !== a.id).map(item => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label>
            <label className="check"><input name="private" type="checkbox" defaultChecked={a.private} /> Özel albüm</label>
            <button className="button small">Kaydet</button>
          </form>
        )}
        {children.length > 0 && <><div className="section-heading"><h2>Alt albümler</h2></div><AlbumCards albums={children} /></>}
        <div className="section-heading"><h2>Fotoğraflar</h2></div>
        <State value={photos}><PhotoGrid photos={list(photos.data)} /></State>
      </State>
    </div>
  );
}

function PhotoForm({ photo }) {
  const { user } = useContext(Auth);
  const albums = useLoad(`/api/albums?username=${url(user?.username || '')}`);
  const categories = useLoad('/api/categories');
  const [params] = useSearchParams();
  const [loc, setLoc] = useState({
    latitude: photo?.latitude != null ? String(photo.latitude) : '',
    longitude: photo?.longitude != null ? String(photo.longitude) : '',
    locationPublished: Boolean(photo?.locationPublished)
  });
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const navigate = useNavigate();

  async function submit(e) {
    e.preventDefault();
    const coordCheck = validateCoords(loc.latitude, loc.longitude, loc.locationPublished);
    if (!coordCheck.ok) {
      setError(coordCheck.error);
      return;
    }
    setBusy(true); setError('');
    try {
      const body = formObject(e.currentTarget);
      body.albumId = Number(body.albumId);
      body.categoryId = body.categoryId ? Number(body.categoryId) : null;
      body.latitude = coordCheck.latitude;
      body.longitude = coordCheck.longitude;
      body.locationPublished = coordCheck.locationPublished;
      const result = await request(`/api/photos/${photo.id}`, { method: 'PUT', body });
      navigate(result?.id ? `/photos/${result.id}` : '/dashboard');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="form panel" onSubmit={submit}>
      <label>Başlık<input name="title" defaultValue={photo?.title || ''} required maxLength="150" /></label>
      <label>Açıklama<textarea name="description" defaultValue={photo?.description || ''} /></label>
      <div className="form-row">
        <label>Albüm<select name="albumId" defaultValue={photo?.albumId || params.get('albumId') || ''} required><option value="" disabled>Albüm seç</option>{list(albums.data).map(a => <option key={a.id} value={a.id}>{a.name}</option>)}</select></label>
        <label>Kategori<select name="categoryId" defaultValue={photo?.categoryId || ''}><option value="">Kategori seç</option>{list(categories.data).map(c => <option key={c.id} value={c.id}>{c.name}</option>)}</select></label>
      </div>
      <label>Konum (metin)<input name="location" defaultValue={photo?.location || ''} /></label>
      <label>Etiketler <small>(virgülle ayır)</small><input name="tags" defaultValue={Array.isArray(photo?.tags) ? photo.tags.map(t => typeof t === 'string' ? t : t.name).join(', ') : ''} /></label>
      <LocationPicker
        latitude={loc.latitude}
        longitude={loc.longitude}
        locationPublished={loc.locationPublished}
        exifGpsSuggestion={photo?.exifGpsSuggestion || null}
        disabled={busy}
        onChange={setLoc}
      />
      <ErrorMessage message={error} />
      <button className="button" disabled={busy}>{busy ? 'İşleniyor…' : 'Değişiklikleri kaydet ↗'}</button>
    </form>
  );
}

function UploadContent({ user }) {
  const albums = useLoad(`/api/albums?username=${url(user.username)}`);
  const categories = useLoad('/api/categories');
  const [params] = useSearchParams();
  return (
    <div className="page narrow">
      <PageHeading eyebrow="YENİ FOTOĞRAF" title="Karelerini paylaş.">
        Birden fazla fotoğrafı sürükle-bırak veya dosya seçiciyle yükle. EXIF kamera bilgileri otomatik okunur; GPS verileri varsayılan olarak gizlidir.
      </PageHeading>
      <State value={albums}>
        <State value={categories}>
          <BatchUpload albums={list(albums.data)} categories={list(categories.data)} initialAlbumId={params.get('albumId') || ''} />
        </State>
      </State>
    </div>
  );
}
function Upload() { const { user } = useContext(Auth); return <RequireAuth>{user && <UploadContent user={user} />}</RequireAuth>; }
function EditPhoto() {
  const { id } = useParams();
  const photo = useLoad(`/api/photos/${id}`);
  return <RequireAuth><div className="page narrow"><PageHeading eyebrow="FOTOĞRAF" title="Fotoğrafı düzenle." /><State value={photo}>{photo.data && <PhotoForm photo={photo.data} />}</State></div></RequireAuth>;
}

function PhotoCollectionBox({ photoId }) {
  const collections = useLoad('/api/collections');
  const saved = useLoad(`/api/collections/photo/${photoId}`);
  const [open, setOpen] = useState(false);
  const [newName, setNewName] = useState('');
  const [status, setStatus] = useState('');

  const savedSet = new Set(list(saved.data));

  async function quickFavorite() {
    setStatus('');
    try {
      const fav = await request('/api/collections/favorites', { method: 'POST' });
      if (savedSet.has(fav.id)) {
        await request(`/api/collections/${fav.id}/photos/${photoId}`, { method: 'DELETE' });
        setStatus('Favorilerden çıkarıldı.');
      } else {
        await request(`/api/collections/${fav.id}/photos/${photoId}`, { method: 'POST' });
        setStatus('Favorilere kaydedildi.');
      }
      collections.reload();
      saved.reload();
    } catch (err) {
      setStatus(err.message);
    }
  }

  async function toggleCollection(colId) {
    setStatus('');
    try {
      const method = savedSet.has(colId) ? 'DELETE' : 'POST';
      await request(`/api/collections/${colId}/photos/${photoId}`, { method });
      saved.reload();
    } catch (err) {
      setStatus(err.message);
    }
  }

  async function createAndAdd(e) {
    e.preventDefault();
    if (!newName.trim()) return;
    setStatus('');
    try {
      const created = await request('/api/collections', { method: 'POST', body: { name: newName.trim() } });
      await request(`/api/collections/${created.id}/photos/${photoId}`, { method: 'POST' });
      setNewName('');
      collections.reload();
      saved.reload();
      setStatus('Yeni koleksiyona kaydedildi.');
    } catch (err) {
      setStatus(err.message);
    }
  }

  return (
    <div className="collection-picker">
      <div className="actions compact">
        <button type="button" className="button small" onClick={quickFavorite}>★ Favorilere kaydet</button>
        <button type="button" className="text-link link" onClick={() => setOpen(!open)}>
          {open ? 'Koleksiyon seçimini kapat' : `Koleksiyonlara ekle (${savedSet.size})`}
        </button>
      </div>
      {status && <small className="muted" role="status">{status}</small>}
      {open && (
        <div className="panel compact-panel" role="dialog" aria-label="Koleksiyon seçimi">
          {list(collections.data).length === 0 ? (
            <p className="muted">Henüz koleksiyonun yok; aşağıdan oluşturabilirsin.</p>
          ) : (
            <div className="collection-checklist">
              {list(collections.data).map(col => (
                <label className="check" key={col.id}>
                  <input type="checkbox" checked={savedSet.has(col.id)} onChange={() => toggleCollection(col.id)} />
                  <span>{col.name}</span>
                </label>
              ))}
            </div>
          )}
          <form className="inline-form compact-inline" onSubmit={createAndAdd}>
            <input value={newName} onChange={e => setNewName(e.target.value)} maxLength="100" placeholder="Yeni koleksiyon adı" />
            <button className="button small">Oluştur ve ekle</button>
          </form>
        </div>
      )}
    </div>
  );
}

function Photo() {
  const { id } = useParams();
  const photo = useLoad(`/api/photos/${id}`);
  const comments = useLoad(`/api/photos/${id}/comments`);
  const { user } = useContext(Auth);
  const [error, setError] = useState('');
  const [editing, setEditing] = useState(null);
  const navigate = useNavigate();

  useEffect(() => {
    if (!photo.data?.id) return;
    request(`/api/photos/${photo.data.id}/view`, { method: 'POST' }).catch(() => {});
  }, [photo.data?.id]);

  async function like() {
    try {
      await request(`/api/photos/${id}/like`, { method: photo.data?.liked ? 'DELETE' : 'POST' });
      photo.reload();
    } catch (err) { setError(err.message); }
  }
  async function comment(e) {
    e.preventDefault();
    try {
      await request(editing ? `/api/comments/${editing}` : `/api/photos/${id}/comments`, { method: editing ? 'PUT' : 'POST', body: formObject(e.currentTarget) });
      e.target.reset();
      setEditing(null);
      comments.reload();
    } catch (err) { setError(err.message); }
  }
  async function deleteComment(commentId) {
    if (!confirm('Yorum silinsin mi?')) return;
    try {
      await request(`/api/comments/${commentId}`, { method: 'DELETE' });
      comments.reload();
    } catch (err) { setError(err.message); }
  }
  async function deletePhoto() {
    if (!confirm('Fotoğraf çöp kutusuna taşınsın mı? 10 gün içinde geri yükleyebilirsin.')) return;
    try {
      await request(`/api/photos/${id}`, { method: 'DELETE' });
      navigate('/trash');
    } catch (err) { setError(err.message); }
  }

  const exifRows = exifSummaryItems(photo.data?.exif);

  return (
    <div className="page">
      <State value={photo}>
        {photo.data && (
          <>
            <Link className="back" to="/explore">← Galeriye dön</Link>
            <div className="photo-detail">
              <div className="detail-image">
                {photo.data.imageUrl && <img src={photo.data.imageUrl} alt={photo.data.title} />}
              </div>
              <div>
                <div className="eyebrow">FOTOĞRAF / {photo.data.id}</div>
                <h1>{photo.data.title}</h1>
                {photo.data.moderationHidden && (
                  <p className="error">Bu fotoğraf moderasyon nedeniyle herkese açık görünümden gizlendi.</p>
                )}
                <p>{photo.data.description}</p>
                {photo.data.location && <p className="muted">⌁ {photo.data.location}</p>}
                {photo.data.locationPublished && photo.data.latitude != null && (
                  <p className="muted">
                    📍 Yayınlanan harita konumu: {photo.data.latitude}, {photo.data.longitude} · <Link className="text-link" to="/map">Haritada gör ↗</Link>
                  </p>
                )}
                <p><Link to={`/users/${url(photo.data.ownerUsername)}`}>@{photo.data.ownerUsername}</Link></p>
                <div className="tags">
                  {(photo.data.tags || []).map(t => <span key={typeof t === 'string' ? t : t.id}>#{typeof t === 'string' ? t : t.name}</span>)}
                </div>
                <button className="like" onClick={like} disabled={!user} aria-label={photo.data.liked ? 'Beğeniyi kaldır' : 'Beğen'}>
                  {photo.data.liked ? '♥' : '♡'} {photo.data.likeCount || 0}
                </button>
                {user && <PhotoCollectionBox photoId={photo.data.id} />}
                {!user && <p className="muted">Beğenmek, kaydetmek ve yorum yapmak için <Link to="/login">giriş yap</Link>.</p>}
                {user?.username === photo.data.ownerUsername && (
                  <div className="actions">
                    <Link className="text-link" to={`/photos/${id}/edit`}>Düzenle / Konum ayarla ↗</Link>
                    <button className="link danger" onClick={deletePhoto}>Çöp kutusuna taşı</button>
                  </div>
                )}

                {exifRows.length > 0 && (
                  <section className="exif-panel" aria-label="Fotoğraf EXIF Bilgileri">
                    <div className="eyebrow">FOTOĞRAF BİLGİLERİ (EXIF)</div>
                    <dl className="exif-grid">
                      {exifRows.map(([k, v]) => (
                        <div key={k}><dt>{k}</dt><dd>{v}</dd></div>
                      ))}
                    </dl>
                  </section>
                )}
              </div>
            </div>
            <ErrorMessage message={error} />
            <div className="comments">
              <div className="section-heading"><h2>Yorumlar</h2></div>
              <State value={comments}>
                {list(comments.data).length ? list(comments.data).map(c => (
                  <article className="comment" key={c.id}>
                    <div><strong>@{c.username}</strong><p>{c.content}</p></div>
                    {user?.username === c.username && (
                      <div className="comment-actions">
                        <button className="link" onClick={() => setEditing(c.id)}>Düzenle</button>
                        <button className="link danger" onClick={() => deleteComment(c.id)}>Sil</button>
                      </div>
                    )}
                  </article>
                )) : <Empty>İlk yorumu sen yap.</Empty>}
              </State>
              {user && (
                <form className="form" onSubmit={comment} key={editing || 'new'}>
                  <label>{editing ? 'Yorumu düzenle' : 'Yorum ekle'}<textarea name="content" defaultValue={editing ? list(comments.data).find(c => c.id === editing)?.content : ''} required maxLength="250" /></label>
                  <div className="actions">
                    <button className="button small">{editing ? 'Kaydet' : 'Yorum gönder'} ↗</button>
                    {editing && <button type="button" className="link" onClick={() => setEditing(null)}>Vazgeç</button>}
                  </div>
                </form>
              )}
            </div>
          </>
        )}
      </State>
    </div>
  );
}

function Contacts() {
  const [tab, setTab] = useState('incoming');
  const contacts = useLoad(`/api/contacts/${tab}`);
  const [error, setError] = useState('');
  async function update(id, status) {
    try {
      await request(`/api/contacts/${id}`, { method: 'PATCH', body: { status } });
      contacts.reload();
    } catch (err) { setError(err.message); }
  }
  const status = value => ({ 0: 'Bekliyor', 1: 'Kabul edildi', 2: 'Reddedildi', PENDING: 'Bekliyor', ACCEPTED: 'Kabul edildi', REJECTED: 'Reddedildi' })[value] || String(value);
  return (
    <RequireAuth>
      <div className="page narrow">
        <PageHeading eyebrow="İLETİŞİM" title="İsteklerin." />
        <div className="tabs">
          <button className={tab === 'incoming' ? 'active' : ''} onClick={() => setTab('incoming')}>Gelen</button>
          <button className={tab === 'outgoing' ? 'active' : ''} onClick={() => setTab('outgoing')}>Giden</button>
        </div>
        <ErrorMessage message={error} />
        <State value={contacts}>
          {list(contacts.data).length ? list(contacts.data).map(c => (
            <article className="request-card" key={c.id}>
              <div><strong>@{tab === 'incoming' ? c.requesterUsername : c.requesteeUsername}</strong><p>{c.message}</p><span className="eyebrow">{status(c.status)}</span></div>
              {tab === 'incoming' && (c.status === 0 || c.status === 'PENDING') && (
                <div className="actions">
                  <button className="button small" onClick={() => update(c.id, 1)}>Kabul et</button>
                  <button className="link danger" onClick={() => update(c.id, 2)}>Reddet</button>
                </div>
              )}
            </article>
          )) : <Empty>Bu bölümde henüz istek yok.</Empty>}
        </State>
      </div>
    </RequireAuth>
  );
}

createRoot(document.getElementById('root')).render(<BrowserRouter><App /></BrowserRouter>);
