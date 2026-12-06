export function formatDate(value) {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return date.toLocaleString('tr-TR', {
    year: 'numeric', month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit'
  });
}

export function notificationText(item) {
  const actor = item?.actor ? `@${item.actor}` : 'Bir kullanıcı';
  switch (item?.eventType) {
    case 'FOLLOW': return `${actor} seni takip etmeye başladı.`;
    case 'LIKE': return `${actor} bir fotoğrafını beğendi.`;
    case 'COMMENT': return `${actor} bir fotoğrafına yorum yaptı.`;
    case 'CONTACT_REQUEST': return `${actor} sana iletişim isteği gönderdi.`;
    case 'CONTACT_ACCEPTED': return `${actor} iletişim isteğini kabul etti.`;
    case 'CONTACT_REJECTED': return `${actor} iletişim isteğini reddetti.`;
    default: return `${actor} yeni bir etkileşimde bulundu.`;
  }
}

export function validateCoords(latText, lngText, publish) {
  const hasLat = latText !== '' && latText !== null && latText !== undefined;
  const hasLng = lngText !== '' && lngText !== null && lngText !== undefined;
  if (!hasLat && !hasLng) {
    if (publish) return { ok: false, error: 'Konumu haritada yayınlamak için geçerli enlem ve boylam girin.' };
    return { ok: true, latitude: null, longitude: null, locationPublished: false };
  }
  if (hasLat !== hasLng) {
    return { ok: false, error: 'Enlem ve boylam birlikte girilmelidir.' };
  }
  const lat = Number(latText);
  const lng = Number(lngText);
  if (!Number.isFinite(lat) || lat < -90 || lat > 90) {
    return { ok: false, error: 'Enlem -90 ile 90 arasında olmalıdır.' };
  }
  if (!Number.isFinite(lng) || lng < -180 || lng > 180) {
    return { ok: false, error: 'Boylam -180 ile 180 arasında olmalıdır.' };
  }
  return {
    ok: true,
    latitude: Number(lat.toFixed(6)),
    longitude: Number(lng.toFixed(6)),
    locationPublished: Boolean(publish)
  };
}

/** Deterministically fans out markers sharing identical coordinates so each photo remains clickable. */
export function spreadOverlappingMarkers(markers) {
  const buckets = new Map();
  return markers.map(marker => {
    const lat = Number(marker.latitude);
    const lng = Number(marker.longitude);
    const key = `${lat.toFixed(4)},${lng.toFixed(4)}`;
    const index = buckets.get(key) || 0;
    buckets.set(key, index + 1);
    if (index === 0) return { ...marker, displayLat: lat, displayLng: lng };
    const angle = index * 2.399963229728653; // golden angle
    const radius = 0.00035 * Math.sqrt(index);
    return {
      ...marker,
      displayLat: Number((lat + Math.cos(angle) * radius).toFixed(6)),
      displayLng: Number((lng + Math.sin(angle) * radius).toFixed(6))
    };
  });
}

export function exifSummaryItems(exif) {
  if (!exif) return [];
  const rows = [];
  const camera = [exif.cameraMake, exif.cameraModel].filter(Boolean).join(' ');
  if (camera) rows.push(['Kamera', camera]);
  if (exif.lensModel) rows.push(['Lens', exif.lensModel]);
  if (exif.capturedAt) rows.push(['Çekim tarihi', formatDate(exif.capturedAt)]);
  if (exif.focalLength) rows.push(['Odak uzaklığı', exif.focalLength]);
  if (exif.aperture) rows.push(['Diyafram', exif.aperture]);
  if (exif.exposureTime) rows.push(['Enstantane', exif.exposureTime]);
  if (exif.iso) rows.push(['ISO', String(exif.iso)]);
  if (exif.imageWidth && exif.imageHeight) rows.push(['Çözünürlük', `${exif.imageWidth} × ${exif.imageHeight} px`]);
  if (exif.orientation) rows.push(['Yönelim', `EXIF #${exif.orientation}`]);
  return rows;
}
