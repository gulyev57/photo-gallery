package com.photogallery.backend.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.Transformation;
import com.cloudinary.utils.ObjectUtils;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Restricted Cloudinary storage. Signed delivery URLs are used only by the server. */
@Service
public class CloudinaryService {
    private static final int MAX_FILE = 10 * 1024 * 1024;
    private static final Logger log = LoggerFactory.getLogger(CloudinaryService.class);
    private final Cloudinary cloud;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build();

    public CloudinaryService() {
        String name = System.getenv("CLOUDINARY_CLOUD_NAME"), key = System.getenv("CLOUDINARY_API_KEY"), secret = System.getenv("CLOUDINARY_API_SECRET");
        cloud = name == null || name.isBlank() || key == null || key.isBlank() || secret == null || secret.isBlank()
                ? null : new Cloudinary(ObjectUtils.asMap("cloud_name", name, "api_key", key, "api_secret", secret, "secure", true));
    }
    private Cloudinary client() {
        if (cloud == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cloudinary is not configured");
        return cloud;
    }
    static void validateImage(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > MAX_FILE) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image must be 1 byte to 10 MB");
        try {
            byte[] b = file.getInputStream().readNBytes(12);
            boolean jpg = b.length >= 3 && (b[0]&255)==255 && (b[1]&255)==216 && (b[2]&255)==255;
            boolean png = b.length >= 8 && (b[0]&255)==137 && b[1]==80 && b[2]==78 && b[3]==71 && b[4]==13 && b[5]==10 && b[6]==26 && b[7]==10;
            boolean webp = b.length >= 12 && b[0]=='R' && b[1]=='I' && b[2]=='F' && b[3]=='F' && b[8]=='W' && b[9]=='E' && b[10]=='B' && b[11]=='P';
            if (!jpg && !png && !webp) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only JPEG, PNG, and WebP images are allowed");
        } catch (IOException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot read image", ex); }
    }
    public String upload(MultipartFile file) {
        validateImage(file);
        Cloudinary configured = client();
        String expectedId = "photogallery/" + UUID.randomUUID();
        try {
            Map<?,?> result = configured.uploader().upload(file.getBytes(), ObjectUtils.asMap("resource_type", "image", "type", "authenticated", "public_id", expectedId, "eager", List.of(transform(600), transform(1600))));
            if (!expectedId.equals(result.get("public_id"))) throw new IOException("Unexpected public id in Cloudinary response");
            return expectedId;
        } catch (IOException ex) {
            // Upload may have reached Cloudinary even when its response was lost.
            try { delete(expectedId); } catch (Exception cleanup) { log.error("Cloudinary compensation failed for restricted asset {}", expectedId); }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Image upload failed", ex);
        }
    }
    public void delete(String id) throws IOException { destroyWithResult(id); }
    public String destroyWithResult(String id) throws IOException {
        Map<?, ?> result = client().uploader().destroy(id, ObjectUtils.asMap("resource_type", "image", "type", "authenticated", "invalidate", true));
        Object value = result == null ? null : result.get("result");
        return value == null ? null : value.toString();
    }
    private Transformation<?> transform(int width) {
        // Respect EXIF orientation on delivery and strip embedded image profiles/EXIF/GPS metadata.
        return new Transformation<>().width(width).crop("limit").angle("exif").flags("strip_profile");
    }
    public record Image(byte[] bytes, String contentType) {}
    public Image image(String id, boolean thumbnail) {
        try {
            String url = client().url().secure(true).type("authenticated").signed(true).transformation(transform(thumbnail ? 600 : 1600)).generate(id);
            HttpResponse<byte[]> response = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(25)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200 || response.body().length > MAX_FILE * 2) throw new IOException("Cloudinary delivery failed");
            String type = response.headers().firstValue("content-type").orElse("application/octet-stream");
            if (!type.startsWith("image/")) throw new IOException("Unexpected image content type");
            return new Image(response.body(), type);
        } catch (IOException ex) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Image delivery failed", ex); }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Image delivery interrupted", ex); }
    }
}
