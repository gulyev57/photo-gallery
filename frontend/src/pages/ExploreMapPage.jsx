import React, { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import { request } from '../api';
import { spreadOverlappingMarkers } from '../v2Helpers';

const OSM_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
const OSM_ATTR = '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">OpenStreetMap</a> katkıda bulunanları';

const pinIcon = L.divIcon({
  className: 'map-pin-icon',
  html: '<span>●</span>',
  iconSize: [24, 24],
  iconAnchor: [12, 12]
});

function escapeHtml(text) {
  return String(text || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

export function ExploreMapPage({ useLoad, PageHeading, ErrorMessage, list }) {
  const categories = useLoad('/api/categories');
  const [category, setCategory] = useState('');
  const [tag, setTag] = useState('');
  const [markers, setMarkers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const mapContainerRef = useRef(null);
  const mapRef = useRef(null);
  const layerRef = useRef(null);

  async function loadMarkers(bounds = null, catVal = category, tagVal = tag) {
    setLoading(true);
    setError('');
    try {
      const params = new URLSearchParams({ limit: '200' });
      if (catVal) params.set('category', catVal);
      if (tagVal.trim()) params.set('tag', tagVal.trim());
      if (bounds) {
        params.set('minLat', Math.max(-90, bounds.getSouth()).toFixed(6));
        params.set('maxLat', Math.min(90, bounds.getNorth()).toFixed(6));
        params.set('minLng', Math.max(-180, bounds.getWest()).toFixed(6));
        params.set('maxLng', Math.min(180, bounds.getEast()).toFixed(6));
      }
      const data = await request(`/api/map/photos?${params.toString()}`);
      setMarkers(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (!mapContainerRef.current || mapRef.current) return;
    const map = L.map(mapContainerRef.current).setView([39.92, 32.85], 5);
    L.tileLayer(OSM_TILE_URL, { maxZoom: 19, attribution: OSM_ATTR }).addTo(map);
    const layer = L.layerGroup().addTo(map);
    mapRef.current = map;
    layerRef.current = layer;
    loadMarkers(null, '', '');
    return () => {
      map.remove();
      mapRef.current = null;
      layerRef.current = null;
    };
  }, []);

  useEffect(() => {
    const layer = layerRef.current;
    const map = mapRef.current;
    if (!layer || !map) return;
    layer.clearLayers();
    const spread = spreadOverlappingMarkers(markers);
    const points = [];
    for (const item of spread) {
      const pos = [item.displayLat, item.displayLng];
      points.push(pos);
      const popupHtml =
        `<div class="map-popup">` +
        `<img src="${escapeHtml(item.thumbnailUrl)}" alt="${escapeHtml(item.title)}" />` +
        `<strong>${escapeHtml(item.title)}</strong>` +
        `<small>@${escapeHtml(item.ownerUsername)}${item.location ? ' · ' + escapeHtml(item.location) : ''}</small>` +
        `<a href="${escapeHtml(item.url)}">Fotoğrafı aç ↗</a>` +
        `</div>`;
      L.marker(pos, { icon: pinIcon }).bindPopup(popupHtml).addTo(layer);
    }
    if (points.length === 1) {
      map.setView(points[0], 11);
    } else if (points.length > 1) {
      map.fitBounds(points, { padding: [40, 40], maxZoom: 13 });
    }
  }, [markers]);

  function onFilterSubmit(e) {
    e.preventDefault();
    loadMarkers(null, category, tag);
  }

  function searchViewport() {
    if (!mapRef.current) return;
    loadMarkers(mapRef.current.getBounds(), category, tag);
  }

  return (
    <div className="page">
      <PageHeading eyebrow="KEŞFET / HARİTA" title="Konuma Göre Fotoğraflar.">
        Yalnızca fotoğraf sahibinin açık onayıyla yayınlanan herkese açık konumlar haritada görünür.
      </PageHeading>
      <form className="filter-bar map-filter-bar" onSubmit={onFilterSubmit}>
        <label>
          <span className="sr-only">Kategori</span>
          <select value={category} onChange={e => setCategory(e.target.value)}>
            <option value="">Tüm kategoriler</option>
            {list(categories.data).map(c => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </label>
        <label>
          <span className="sr-only">Etiket</span>
          <input value={tag} onChange={e => setTag(e.target.value)} placeholder="Etiket ile filtrele" />
        </label>
        <button className="button small">Filtrele</button>
        <button type="button" className="button small" onClick={searchViewport}>Bu alanda ara</button>
      </form>
      <ErrorMessage message={error} />
      <p className="muted" role="status">
        {loading ? 'Harita verileri yükleniyor…' : markers.length === 0 ? 'Seçilen alanda yayınlanmış konumlu fotoğraf bulunamadı.' : `${markers.length} fotoğraf gösteriliyor (en fazla 200).`}
      </p>
      <div className="explore-map-canvas" ref={mapContainerRef} aria-label="Fotoğraf keşif haritası" />
      <p className="muted map-attribution-note">
        Harita karoları OpenStreetMap standart sunucusu tarafından sağlanır (© OpenStreetMap contributors). Üretim ortamında yüksek trafik için özel veya ticari karo sağlayıcısı önerilir.
      </p>
    </div>
  );
}
