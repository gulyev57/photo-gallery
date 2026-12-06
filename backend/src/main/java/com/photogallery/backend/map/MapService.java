package com.photogallery.backend.map;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Bounded public map discovery returning ONLY photos with explicit user publication consent,
 * active non-private album ancestry, non-deleted state, and non-moderated/non-suspended owners.
 */
@Service
public class MapService {
    private static final int MAX_LIMIT = 200;
    private static final BigDecimal MIN_LAT = BigDecimal.valueOf(-90);
    private static final BigDecimal MAX_LAT = BigDecimal.valueOf(90);
    private static final BigDecimal MIN_LNG = BigDecimal.valueOf(-180);
    private static final BigDecimal MAX_LNG = BigDecimal.valueOf(180);

    private static final String HIDDEN_ALBUMS_CTE =
        "WITH RECURSIVE hidden_albums AS (" +
        "  SELECT id FROM albums WHERE privacy = 1 OR deleted_at IS NOT NULL OR effective_deleted = 1 " +
        "  UNION DISTINCT " +
        "  SELECT a.id FROM albums a JOIN hidden_albums h ON a.parent_album_id = h.id" +
        ") ";

    private final JdbcTemplate jdbc;

    public MapService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> publishedPhotos(BigDecimal minLat, BigDecimal maxLat,
                                                     BigDecimal minLng, BigDecimal maxLng,
                                                     Long categoryId, String tag, int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Limit must be between 1 and " + MAX_LIMIT);
        }
        validateBound(minLat, MIN_LAT, MAX_LAT, "minLat");
        validateBound(maxLat, MIN_LAT, MAX_LAT, "maxLat");
        validateBound(minLng, MIN_LNG, MAX_LNG, "minLng");
        validateBound(maxLng, MIN_LNG, MAX_LNG, "maxLng");
        if (minLat != null && maxLat != null && minLat.compareTo(maxLat) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "minLat cannot exceed maxLat");
        }
        if (minLng != null && maxLng != null && minLng.compareTo(maxLng) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "minLng cannot exceed maxLng");
        }

        StringBuilder sql = new StringBuilder(HIDDEN_ALBUMS_CTE)
            .append("SELECT p.id, p.title, p.location, p.latitude, p.longitude, ")
            .append("u.username AS ownerUsername, p.category_id AS categoryId ")
            .append("FROM photos p ")
            .append("JOIN albums a ON a.id = p.album_id ")
            .append("JOIN users u ON u.id = a.user_id ")
            .append("LEFT JOIN user_security us ON us.user_id = u.id ")
            .append("WHERE p.deleted_at IS NULL ")
            .append("AND p.moderation_hidden = 0 ")
            .append("AND p.location_published = 1 ")
            .append("AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL ")
            .append("AND COALESCE(us.suspended, 0) = 0 ")
            .append("AND p.album_id NOT IN (SELECT id FROM hidden_albums) ");

        List<Object> params = new ArrayList<>();
        if (minLat != null) { sql.append("AND p.latitude >= ? "); params.add(minLat); }
        if (maxLat != null) { sql.append("AND p.latitude <= ? "); params.add(maxLat); }
        if (minLng != null) { sql.append("AND p.longitude >= ? "); params.add(minLng); }
        if (maxLng != null) { sql.append("AND p.longitude <= ? "); params.add(maxLng); }
        if (categoryId != null) { sql.append("AND p.category_id = ? "); params.add(categoryId); }
        if (tag != null && !tag.isBlank()) {
            sql.append("AND EXISTS (SELECT 1 FROM photo_tags pt JOIN tags t ON t.id = pt.tag_id WHERE pt.photo_id = p.id AND LOWER(t.tag) = LOWER(?)) ");
            params.add(tag.trim());
        }
        sql.append("ORDER BY p.id DESC LIMIT ?");
        params.add(limit);

        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get("id")).longValue();
            Map<String, Object> item = new LinkedHashMap<>(row);
            item.put("thumbnailUrl", "/api/photos/" + id + "/image?size=thumb");
            item.put("url", "/photos/" + id);
            result.add(item);
        }
        return result;
    }

    private static void validateBound(BigDecimal value, BigDecimal min, BigDecimal max, String name) {
        if (value != null && (value.compareTo(min) < 0 || value.compareTo(max) > 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, name + " is out of range");
        }
    }
}
