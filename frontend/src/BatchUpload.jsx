import React, { useEffect, useRef, useState } from 'react';
import { request } from './api';
import { uploadPending, validateFiles } from './uploadQueue';
import { LocationPicker } from './components/LocationPicker';
import { validateCoords } from './v2Helpers';

/** Each file is an independent request; failed items can be retried without duplicating successes. */
export function BatchUpload({ albums, categories, initialAlbumId = '' }) {
  const [items, setItems] = useState([]);
  const itemsRef = useRef(items);
  const fileInputRef = useRef(null);
  const sequence = useRef(0);
  const [albumId, setAlbumId] = useState(initialAlbumId);
  const [categoryId, setCategoryId] = useState('');
  const [tags, setTags] = useState('');
  const [sharedLocation, setSharedLocation] = useState({ latitude: '', longitude: '', locationPublished: false });
  const [showMapPicker, setShowMapPicker] = useState(false);
  const [errors, setErrors] = useState([]);
  const [busy, setBusy] = useState(false);
  const [dragging, setDragging] = useState(false);

  useEffect(() => { itemsRef.current = items; }, [items]);
  useEffect(() => () => { itemsRef.current.forEach(item => URL.revokeObjectURL(item.preview)); }, []);

  function addFiles(files) {
    const result = validateFiles(Array.from(files), Math.max(0, 20 - items.length));
    setErrors(result.errors);
    const added = result.accepted.map(file => ({
      id: ++sequence.current,
      file,
      preview: URL.createObjectURL(file),
      title: file.name.replace(/\.[^.]+$/, '').slice(0, 150),
      description: '',
      location: '',
      categoryId: '',
      tags: '',
      status: 'pending',
      error: ''
    }));
    setItems(previous => [...previous, ...added]);
  }

  function change(id, key, value) {
    setItems(previous => previous.map(item => item.id === id ? { ...item, [key]: value } : item));
  }

  function remove(id) {
    setItems(previous => {
      const item = previous.find(entry => entry.id === id);
      if (item) URL.revokeObjectURL(item.preview);
      return previous.filter(entry => entry.id !== id);
    });
  }

  function onDropzoneKeyDown(event) {
    if (busy) return;
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      fileInputRef.current?.click();
    }
  }

  async function submit(event) {
    event.preventDefault();
    if (!albumId || !items.some(item => item.status !== 'success')) return;
    if (items.some(item => item.status !== 'success' && !item.title.trim())) {
      setErrors(['Her fotoğraf için başlık girin.']);
      return;
    }
    const coordCheck = validateCoords(sharedLocation.latitude, sharedLocation.longitude, sharedLocation.locationPublished);
    if (!coordCheck.ok) {
      setErrors([coordCheck.error]);
      return;
    }
    setBusy(true);
    setErrors([]);
    try {
      const result = await uploadPending(items, async item => {
        const form = new FormData();
        form.append('file', item.file);
        form.append('albumId', albumId);
        form.append('title', item.title.trim());
        if (item.description) form.append('description', item.description);
        if (item.location) form.append('location', item.location);
        if (item.categoryId || categoryId) form.append('categoryId', item.categoryId || categoryId);
        if (item.tags || tags) form.append('tags', item.tags || tags);
        if (coordCheck.latitude !== null && coordCheck.longitude !== null) {
          form.append('latitude', String(coordCheck.latitude));
          form.append('longitude', String(coordCheck.longitude));
          form.append('locationPublished', String(coordCheck.locationPublished));
        }
        return request('/api/photos', { method: 'POST', body: form });
      }, setItems);
      setItems(result);
    } finally {
      setBusy(false);
    }
  }

  const completedCount = items.filter(i => i.status === 'success').length;
  const progressPercent = items.length ? Math.round((completedCount / items.length) * 100) : 0;

  return (
    <form className="form panel" onSubmit={submit}>
      <div
        className={`dropzone ${dragging ? 'dragging' : ''}`}
        role="button"
        tabIndex={busy ? -1 : 0}
        aria-label="Fotoğraf dosyalarını sürükleyip bırakın veya seçmek için Enter tuşuna basın"
        onKeyDown={onDropzoneKeyDown}
        onDragOver={event => { event.preventDefault(); if (!busy) setDragging(true); }}
        onDragLeave={() => setDragging(false)}
        onDrop={event => { event.preventDefault(); setDragging(false); if (!busy) addFiles(event.dataTransfer.files); }}
      >
        <label>
          Fotoğrafları buraya sürükleyip bırakın veya seçin
          <input
            ref={fileInputRef}
            type="file"
            accept="image/jpeg,image/png,image/webp"
            multiple
            disabled={busy}
            onChange={event => { addFiles(event.target.files); event.target.value = ''; }}
          />
        </label>
        <small>JPEG, PNG, WebP · dosya başına en fazla 10 MB · en fazla 20 dosya · EXIF fotoğraf bilgileri otomatik okunur (GPS gizli kalır)</small>
      </div>

      <div className="form-row">
        <label>
          Albüm
          <select value={albumId} onChange={e => setAlbumId(e.target.value)} required disabled={busy}>
            <option value="">Albüm seç</option>
            {albums.map(a => <option key={a.id} value={a.id}>{a.name}</option>)}
          </select>
        </label>
        <label>
          Varsayılan kategori
          <select value={categoryId} onChange={e => setCategoryId(e.target.value)} disabled={busy}>
            <option value="">Kategori seç</option>
            {categories.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </label>
      </div>
      <label>
        Varsayılan etiketler <small>(virgülle ayır)</small>
        <input value={tags} onChange={e => setTags(e.target.value)} disabled={busy} />
      </label>

      <div>
        <button type="button" className="text-link link" onClick={() => setShowMapPicker(prev => !prev)}>
          {showMapPicker ? 'Harita konum seçiciyi gizle' : '+ İsteğe bağlı harita konumu ekle'}
        </button>
      </div>
      {showMapPicker && (
        <LocationPicker
          latitude={sharedLocation.latitude}
          longitude={sharedLocation.longitude}
          locationPublished={sharedLocation.locationPublished}
          disabled={busy}
          onChange={setSharedLocation}
        />
      )}

      {items.length > 0 && (
        <div className="upload-progress" aria-live="polite">
          <div className="upload-progress-bar">
            <div style={{ width: `${progressPercent}%` }} />
          </div>
          <small>Tamamlanan: {completedCount} / {items.length} (%{progressPercent})</small>
        </div>
      )}

      {errors.length > 0 && (
        <div role="alert" className="error">
          {errors.map((error, index) => <p key={index}>{error}</p>)}
        </div>
      )}
      {items.length === 0 && <p className="muted">Henüz dosya seçilmedi.</p>}

      {items.map(item => (
        <section className="upload-item" key={item.id} aria-label={item.file.name}>
          <img src={item.preview} alt="" />
          <div className="upload-details">
            <strong>{item.file.name}</strong>
            <label>Başlık<input value={item.title} maxLength="150" required disabled={busy || item.status === 'success'} onChange={e => change(item.id, 'title', e.target.value)} /></label>
            <label>Açıklama<textarea value={item.description} disabled={busy || item.status === 'success'} onChange={e => change(item.id, 'description', e.target.value)} /></label>
            <label>Konum (metin)<input value={item.location} maxLength="255" disabled={busy || item.status === 'success'} onChange={e => change(item.id, 'location', e.target.value)} /></label>
            <label>Bu fotoğrafın kategorisi<select value={item.categoryId} disabled={busy || item.status === 'success'} onChange={e => change(item.id, 'categoryId', e.target.value)}><option value="">Varsayılanı kullan</option>{categories.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}</select></label>
            <label>Bu fotoğrafın etiketleri<input value={item.tags} placeholder="Boşsa varsayılanı kullan" disabled={busy || item.status === 'success'} onChange={e => change(item.id, 'tags', e.target.value)} /></label>
            <p role="status">
              {item.status === 'success' ? '✓ Yüklendi' : item.status === 'uploading' ? 'Yükleniyor…' : item.status === 'error' ? `Yüklenemedi: ${item.error}` : 'Yükleme bekliyor'}
            </p>
            {item.result?.id && <a className="text-link" href={`/photos/${item.result.id}`}>Fotoğrafı gör ↗</a>}
            <button type="button" className="link danger" disabled={busy} onClick={() => remove(item.id)}>Listeden çıkar</button>
          </div>
        </section>
      ))}
      <button className="button" disabled={busy || !items.some(item => item.status !== 'success')}>
        {busy ? 'Yükleniyor…' : 'Bekleyenleri yükle / tekrar dene'}
      </button>
    </form>
  );
}
