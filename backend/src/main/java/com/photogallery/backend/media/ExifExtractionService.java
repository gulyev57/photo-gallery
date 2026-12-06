package com.photogallery.backend.media;

import com.drew.imaging.ImageMetadataReader;
import com.drew.lang.GeoLocation;
import com.drew.metadata.Metadata;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifSubIFDDirectory;
import com.drew.metadata.exif.GpsDirectory;
import com.drew.metadata.jpeg.JpegDirectory;
import com.drew.metadata.png.PngDirectory;
import com.drew.metadata.webp.WebpDirectory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Extracts whitelisted photographic EXIF fields safely without storing serial numbers or owner PII.
 * Embedded GPS coordinates are stored strictly as private suggestions for the owner and never published automatically.
 */
@Service
public class ExifExtractionService {
    private static final Logger log = LoggerFactory.getLogger(ExifExtractionService.class);
    private final JdbcTemplate jdbc;

    public ExifExtractionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record ExifData(
        String cameraMake, String cameraModel, String lensModel, LocalDateTime capturedAt,
        Integer iso, String aperture, String exposureTime, String focalLength,
        Integer imageWidth, Integer imageHeight, Integer orientation,
        BigDecimal gpsLatitude, BigDecimal gpsLongitude
    ) {
        public static ExifData empty() {
            return new ExifData(null, null, null, null, null, null, null, null, null, null, null, null, null);
        }

        public boolean hasAnyData() {
            return cameraMake != null || cameraModel != null || lensModel != null || capturedAt != null
                || iso != null || aperture != null || exposureTime != null || focalLength != null
                || imageWidth != null || imageHeight != null || orientation != null
                || gpsLatitude != null || gpsLongitude != null;
        }
    }

    public record PublicExifView(
        String cameraMake, String cameraModel, String lensModel, LocalDateTime capturedAt,
        Integer iso, String aperture, String exposureTime, String focalLength,
        Integer imageWidth, Integer imageHeight, Integer orientation
    ) {}

    public record OwnerGpsSuggestion(BigDecimal latitude, BigDecimal longitude) {}

    public ExifData extract(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0) return ExifData.empty();
        try {
            Metadata metadata = ImageMetadataReader.readMetadata(new ByteArrayInputStream(imageBytes));

            ExifIFD0Directory ifd0 = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
            ExifSubIFDDirectory subIfd = metadata.getFirstDirectoryOfType(ExifSubIFDDirectory.class);
            GpsDirectory gps = metadata.getFirstDirectoryOfType(GpsDirectory.class);

            String make = ifd0 == null ? null : clean(ifd0.getString(ExifIFD0Directory.TAG_MAKE), 100);
            String model = ifd0 == null ? null : clean(ifd0.getString(ExifIFD0Directory.TAG_MODEL), 120);
            Integer orientation = null;
            if (ifd0 != null && ifd0.containsTag(ExifIFD0Directory.TAG_ORIENTATION)) {
                Integer raw = ifd0.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
                if (raw != null && raw >= 1 && raw <= 8) orientation = raw;
            }

            String lens = subIfd == null ? null : clean(subIfd.getString(ExifSubIFDDirectory.TAG_LENS_MODEL), 150);
            LocalDateTime capturedAt = extractDate(subIfd);
            Integer iso = extractPositiveInt(subIfd, ExifSubIFDDirectory.TAG_ISO_EQUIVALENT, 1, 10_000_000);
            String aperture = subIfd == null ? null : clean(subIfd.getDescription(ExifSubIFDDirectory.TAG_FNUMBER), 32);
            String exposure = subIfd == null ? null : clean(subIfd.getDescription(ExifSubIFDDirectory.TAG_EXPOSURE_TIME), 32);
            String focalLength = subIfd == null ? null : clean(subIfd.getDescription(ExifSubIFDDirectory.TAG_FOCAL_LENGTH), 32);

            Integer width = extractWidth(metadata, subIfd);
            Integer height = extractHeight(metadata, subIfd);

            BigDecimal gpsLat = null;
            BigDecimal gpsLng = null;
            if (gps != null) {
                GeoLocation loc = gps.getGeoLocation();
                if (loc != null && !loc.isZero() && !Double.isNaN(loc.getLatitude()) && !Double.isNaN(loc.getLongitude())) {
                    double lat = loc.getLatitude();
                    double lng = loc.getLongitude();
                    if (lat >= -90.0 && lat <= 90.0 && lng >= -180.0 && lng <= 180.0) {
                        gpsLat = BigDecimal.valueOf(lat).setScale(6, RoundingMode.HALF_UP);
                        gpsLng = BigDecimal.valueOf(lng).setScale(6, RoundingMode.HALF_UP);
                    }
                }
            }

            return new ExifData(make, model, lens, capturedAt, iso, aperture, exposure, focalLength,
                width, height, orientation, gpsLat, gpsLng);
        } catch (Exception ex) {
            log.debug("Skipping malformed or unsupported EXIF metadata: {}", ex.getMessage());
            return ExifData.empty();
        }
    }

    public void save(long photoId, ExifData data) {
        if (jdbc == null || data == null || !data.hasAnyData()) return;
        jdbc.update(
            "INSERT INTO photo_exif(photo_id, camera_make, camera_model, lens_model, captured_at, iso, " +
            "aperture, exposure_time, focal_length, image_width, image_height, orientation, gps_latitude, gps_longitude) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
            "ON DUPLICATE KEY UPDATE camera_make=VALUES(camera_make), camera_model=VALUES(camera_model), " +
            "lens_model=VALUES(lens_model), captured_at=VALUES(captured_at), iso=VALUES(iso), " +
            "aperture=VALUES(aperture), exposure_time=VALUES(exposure_time), focal_length=VALUES(focal_length), " +
            "image_width=VALUES(image_width), image_height=VALUES(image_height), orientation=VALUES(orientation), " +
            "gps_latitude=VALUES(gps_latitude), gps_longitude=VALUES(gps_longitude)",
            photoId, data.cameraMake(), data.cameraModel(), data.lensModel(),
            data.capturedAt() == null ? null : Timestamp.valueOf(data.capturedAt()),
            data.iso(), data.aperture(), data.exposureTime(), data.focalLength(),
            data.imageWidth(), data.imageHeight(), data.orientation(),
            data.gpsLatitude(), data.gpsLongitude());
    }

    public PublicExifView findPublicView(long photoId) {
        if (jdbc == null) return null;
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT camera_make, camera_model, lens_model, captured_at, iso, aperture, exposure_time, " +
            "focal_length, image_width, image_height, orientation FROM photo_exif WHERE photo_id = ?", photoId);
        if (rows.isEmpty()) return null;
        Map<String, Object> r = rows.get(0);
        PublicExifView view = new PublicExifView(
            str(r.get("camera_make")), str(r.get("camera_model")), str(r.get("lens_model")),
            toLocalDateTime(r.get("captured_at")), toInt(r.get("iso")),
            str(r.get("aperture")), str(r.get("exposure_time")), str(r.get("focal_length")),
            toInt(r.get("image_width")), toInt(r.get("image_height")), toInt(r.get("orientation")));
        boolean anyPublic = view.cameraMake() != null || view.cameraModel() != null || view.lensModel() != null
            || view.capturedAt() != null || view.iso() != null || view.aperture() != null
            || view.exposureTime() != null || view.focalLength() != null
            || view.imageWidth() != null || view.imageHeight() != null || view.orientation() != null;
        return anyPublic ? view : null;
    }

    /** Private EXIF GPS suggestion: call ONLY when the viewer is the verified photo owner. */
    public OwnerGpsSuggestion findOwnerGpsSuggestion(long photoId) {
        if (jdbc == null) return null;
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT gps_latitude, gps_longitude FROM photo_exif WHERE photo_id = ? AND gps_latitude IS NOT NULL AND gps_longitude IS NOT NULL",
            photoId);
        if (rows.isEmpty()) return null;
        Map<String, Object> r = rows.get(0);
        return new OwnerGpsSuggestion(toDecimal(r.get("gps_latitude")), toDecimal(r.get("gps_longitude")));
    }

    private static LocalDateTime extractDate(ExifSubIFDDirectory subIfd) {
        if (subIfd == null) return null;
        Date d = subIfd.getDateOriginal(TimeZone.getTimeZone("UTC"));
        if (d == null) return null;
        LocalDateTime ldt = LocalDateTime.ofInstant(d.toInstant(), ZoneOffset.UTC);
        if (ldt.getYear() < 1970 || ldt.getYear() > 2100) return null;
        return ldt;
    }

    private static Integer extractPositiveInt(ExifSubIFDDirectory dir, int tag, int min, int max) {
        if (dir == null || !dir.containsTag(tag)) return null;
        Integer value = dir.getInteger(tag);
        return value != null && value >= min && value <= max ? value : null;
    }

    private static Integer extractWidth(Metadata metadata, ExifSubIFDDirectory subIfd) {
        Integer w = extractPositiveInt(subIfd, ExifSubIFDDirectory.TAG_EXIF_IMAGE_WIDTH, 1, 100_000);
        if (w != null) return w;
        JpegDirectory jpeg = metadata.getFirstDirectoryOfType(JpegDirectory.class);
        if (jpeg != null) {
            Integer jw = jpeg.getInteger(JpegDirectory.TAG_IMAGE_WIDTH);
            if (jw != null && jw > 0 && jw <= 100_000) return jw;
        }
        PngDirectory png = metadata.getFirstDirectoryOfType(PngDirectory.class);
        if (png != null) {
            Integer pw = png.getInteger(PngDirectory.TAG_IMAGE_WIDTH);
            if (pw != null && pw > 0 && pw <= 100_000) return pw;
        }
        WebpDirectory webp = metadata.getFirstDirectoryOfType(WebpDirectory.class);
        if (webp != null) {
            Integer ww = webp.getInteger(WebpDirectory.TAG_IMAGE_WIDTH);
            if (ww != null && ww > 0 && ww <= 100_000) return ww;
        }
        return null;
    }

    private static Integer extractHeight(Metadata metadata, ExifSubIFDDirectory subIfd) {
        Integer h = extractPositiveInt(subIfd, ExifSubIFDDirectory.TAG_EXIF_IMAGE_HEIGHT, 1, 100_000);
        if (h != null) return h;
        JpegDirectory jpeg = metadata.getFirstDirectoryOfType(JpegDirectory.class);
        if (jpeg != null) {
            Integer jh = jpeg.getInteger(JpegDirectory.TAG_IMAGE_HEIGHT);
            if (jh != null && jh > 0 && jh <= 100_000) return jh;
        }
        PngDirectory png = metadata.getFirstDirectoryOfType(PngDirectory.class);
        if (png != null) {
            Integer ph = png.getInteger(PngDirectory.TAG_IMAGE_HEIGHT);
            if (ph != null && ph > 0 && ph <= 100_000) return ph;
        }
        WebpDirectory webp = metadata.getFirstDirectoryOfType(WebpDirectory.class);
        if (webp != null) {
            Integer wh = webp.getInteger(WebpDirectory.TAG_IMAGE_HEIGHT);
            if (wh != null && wh > 0 && wh <= 100_000) return wh;
        }
        return null;
    }

    private static String clean(String value, int maxLen) {
        if (value == null) return null;
        String trimmed = value.replaceAll("[\\p{Cntrl}]", "").trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }
    private static Integer toInt(Object o) { return o instanceof Number n ? n.intValue() : null; }
    private static BigDecimal toDecimal(Object o) {
        if (o instanceof BigDecimal bd) return bd;
        if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue()).setScale(6, RoundingMode.HALF_UP);
        return null;
    }
    private static LocalDateTime toLocalDateTime(Object o) {
        if (o instanceof LocalDateTime ldt) return ldt;
        if (o instanceof Timestamp ts) return ts.toLocalDateTime();
        return null;
    }
}
