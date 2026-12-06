package com.photogallery.backend.map;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/map")
public class MapController {
    private final MapService mapService;

    public MapController(MapService mapService) {
        this.mapService = mapService;
    }

    @GetMapping("/photos")
    public List<Map<String, Object>> photos(
            @RequestParam(required = false) BigDecimal minLat,
            @RequestParam(required = false) BigDecimal maxLat,
            @RequestParam(required = false) BigDecimal minLng,
            @RequestParam(required = false) BigDecimal maxLng,
            @RequestParam(required = false) Long category,
            @RequestParam(required = false) String tag,
            @RequestParam(defaultValue = "200") int limit) {
        return mapService.publishedPhotos(minLat, maxLat, minLng, maxLng, category, tag, limit);
    }
}
