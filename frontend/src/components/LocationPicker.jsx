import React, { useEffect, useRef } from 'react';
import L from 'leaflet';

const OSM_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
const OSM_ATTR = '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">OpenStreetMap</a> katkıda bulunanları';

const pinIcon = L.divIcon({
  className: 'map-pin-icon',
  html: '<span>●</span>',
  iconSize: [24, 24],
  iconAnchor: [12, 12]
});

export function LocationPicker({
  latitude,
  longitude,
  locationPublished,
  exifGpsSuggestion = null,
  disabled = false,
  onChange
}) {
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const markerRef = useRef(null);

  useEffect(() => {
    if (!containerRef.current || mapRef.current) return;
    const initLat = Number.isFinite(Number(latitude)) && latitude !== '' ? Number(latitude) : 41.0082;
    const initLng = Number.isFinite(Number(longitude)) && longitude !== '' ? Number(longitude) : 28.9784;
    const map = L.map(containerRef.current, { scrollWheelZoom: false }).setView([initLat, initLng], latitude !== '' ? 11 : 5);
    L.tileLayer(OSM_TILE_URL, { maxZoom: 19, attribution: OSM_ATTR }).addTo(map);
    map.on('click', event => {
      if (disabled) return;
      const lat = event.latlng.lat.toFixed(6);
      const lng = event.latlng.lng.toFixed(6);
      onChange({ latitude: lat, longitude: lng, locationPublished });
    });
    mapRef.current = map;
    return () => {
      map.remove();
      mapRef.current = null;
      markerRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    const lat = Number(latitude);
    const lng = Number(longitude);
    const valid = latitude !== '' && longitude !== '' && Number.isFinite(lat) && Number.isFinite(lng)
      && lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180;
    if (valid) {
      if (!markerRef.current) {
        markerRef.current = L.marker([lat, lng], { icon: pinIcon }).addTo(map);
      } else {
        markerRef.current.setLatLng([lat, lng]);
      }
      map.setView([lat, lng], Math.max(map.getZoom(), 10));
    } else if (markerRef.current) {
      markerRef.current.remove();
      markerRef.current = null;
    }
  }, [latitude, longitude]);

  const hasCoords = latitude !== '' && longitude !== '';

  return (
    <fieldset className="location-picker">
      <legend>Harita Konumu (İsteğe bağlı ve açık onaylı)</legend>
      <p className="muted">
        Gömülü EXIF GPS verisi asla otomatik yayınlanmaz. Haritada görünmesi için koordinat belirleyip açıkça onay vermelisiniz.
      </p>
      {exifGpsSuggestion && (
        <div className="exif-gps-banner">
          <span>
            EXIF GPS önerisi bulundu: {exifGpsSuggestion.latitude}, {exifGpsSuggestion.longitude}
          </span>
          <button
            type="button"
            className="button small"
            disabled={disabled}
            onClick={() => onChange({
              latitude: String(exifGpsSuggestion.latitude),
              longitude: String(exifGpsSuggestion.longitude),
              locationPublished
            })}
          >
            EXIF konumunu doldur
          </button>
        </div>
      )}
      <div className="form-row">
        <label>
          Enlem (-90 .. 90)
          <input
            type="number"
            step="0.000001"
            min="-90"
            max="90"
            value={latitude}
            disabled={disabled}
            placeholder="41.008200"
            onChange={e => onChange({ latitude: e.target.value, longitude, locationPublished: e.target.value === '' ? false : locationPublished })}
          />
        </label>
        <label>
          Boylam (-180 .. 180)
          <input
            type="number"
            step="0.000001"
            min="-180"
            max="180"
            value={longitude}
            disabled={disabled}
            placeholder="28.978400"
            onChange={e => onChange({ latitude, longitude: e.target.value, locationPublished: e.target.value === '' ? false : locationPublished })}
          />
        </label>
      </div>
      <div className="map-picker-canvas" ref={containerRef} aria-label="Konum seçmek için haritaya tıklayın" />
      <div className="location-picker-footer">
        <label className="check">
          <input
            type="checkbox"
            checked={Boolean(locationPublished)}
            disabled={disabled || !hasCoords}
            onChange={e => onChange({ latitude, longitude, locationPublished: e.target.checked })}
          />
          Bu kesin koordinatları Keşfet Haritası&apos;nda herkese açık olarak yayınla
        </label>
        {hasCoords && (
          <button
            type="button"
            className="link danger"
            disabled={disabled}
            onClick={() => onChange({ latitude: '', longitude: '', locationPublished: false })}
          >
            Konum bilgisini kaldır
          </button>
        )}
      </div>
    </fieldset>
  );
}
