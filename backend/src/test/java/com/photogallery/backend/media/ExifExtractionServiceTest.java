package com.photogallery.backend.media;

import com.photogallery.backend.service.PhotoService;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class ExifExtractionServiceTest {
    private final ExifExtractionService service = new ExifExtractionService(null);

    @Test void extractsCameraOrientationAndPrivateGpsFromControlledJpegExif() throws Exception {
        byte[] jpegWithExif = buildJpegWithExif("Canon", "EOS R6", 6, 41, 0, 29.52, 'N', 28, 58, 42.24, 'E');
        ExifExtractionService.ExifData data = service.extract(jpegWithExif);

        assertEquals("Canon", data.cameraMake());
        assertEquals("EOS R6", data.cameraModel());
        assertEquals(6, data.orientation());
        assertNotNull(data.gpsLatitude());
        assertNotNull(data.gpsLongitude());
        assertTrue(Math.abs(data.gpsLatitude().doubleValue() - 41.0082) < 0.001);
        assertTrue(Math.abs(data.gpsLongitude().doubleValue() - 28.9784) < 0.001);
    }

    @Test void handlesPngWithoutExifGracefullyAndReadsDimensions() throws Exception {
        BufferedImage img = new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);

        ExifExtractionService.ExifData data = service.extract(out.toByteArray());
        assertNull(data.cameraMake());
        assertNull(data.gpsLatitude());
        assertEquals(32, data.imageWidth());
        assertEquals(24, data.imageHeight());
    }

    @Test void handlesMalformedBytesWithoutThrowing() {
        byte[] corrupted = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x00, 0x10, 'E', 'x', 'i', 'f', 0, 0, 1, 2, 3, 4};
        ExifExtractionService.ExifData data = service.extract(corrupted);
        assertNotNull(data);
        assertNull(data.cameraMake());
        assertNull(data.gpsLatitude());
    }

    @Test void validatesMapCoordinateBoundsAndExplicitPublicationConsent() {
        assertDoesNotThrow(() -> PhotoService.validateCoordinates(null, null, false));
        assertDoesNotThrow(() -> PhotoService.validateCoordinates(new BigDecimal("41.008200"), new BigDecimal("28.978400"), true));

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> PhotoService.validateCoordinates(new BigDecimal("91.0"), new BigDecimal("28.0"), false)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> PhotoService.validateCoordinates(new BigDecimal("41.0"), new BigDecimal("-181.0"), false)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> PhotoService.validateCoordinates(new BigDecimal("41.0"), null, false)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> PhotoService.validateCoordinates(null, null, true)).getStatusCode());
    }

    /** Builds a minimal valid JPEG containing an APP1 EXIF segment with IFD0 (Make, Model, Orientation) + GPS IFD. */
    private static byte[] buildJpegWithExif(String make, String model, int orientation,
                                            int latDeg, int latMin, double latSec, char latRef,
                                            int lngDeg, int lngMin, double lngSec, char lngRef) throws Exception {
        BufferedImage img = new BufferedImage(16, 12, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream jpegBase = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", jpegBase);
        byte[] rawJpeg = jpegBase.toByteArray();

        // Build big-endian TIFF block
        byte[] makeBytes = (make + "\0").getBytes(StandardCharsets.US_ASCII);
        byte[] modelBytes = (model + "\0").getBytes(StandardCharsets.US_ASCII);

        int ifd0Offset = 8;
        int ifd0Count = 4; // Make, Model, Orientation, GPSInfoIFDPointer
        int ifd0Size = 2 + ifd0Count * 12 + 4;
        int makeOffset = ifd0Offset + ifd0Size;
        int modelOffset = makeOffset + makeBytes.length;
        int gpsIfdOffset = (modelOffset + modelBytes.length + 1) & ~1;
        int gpsCount = 4; // LatRef, Lat, LngRef, Lng
        int gpsIfdSize = 2 + gpsCount * 12 + 4;
        int latValOffset = gpsIfdOffset + gpsIfdSize;
        int lngValOffset = latValOffset + 24;
        int totalTiff = lngValOffset + 24;

        ByteBuffer tiff = ByteBuffer.allocate(totalTiff).order(ByteOrder.BIG_ENDIAN);
        tiff.put((byte) 'M').put((byte) 'M').putShort((short) 42).putInt(ifd0Offset);

        // IFD0
        tiff.position(ifd0Offset);
        tiff.putShort((short) ifd0Count);
        putIfdEntry(tiff, 0x010F, 2, makeBytes.length, makeOffset);       // Make
        putIfdEntry(tiff, 0x0110, 2, modelBytes.length, modelOffset);     // Model
        putIfdEntry(tiff, 0x0112, 3, 1, orientation << 16);               // Orientation (SHORT in high 16 bits for BE)
        putIfdEntry(tiff, 0x8825, 4, 1, gpsIfdOffset);                    // GPS IFD Pointer
        tiff.putInt(0);

        tiff.position(makeOffset); tiff.put(makeBytes);
        tiff.position(modelOffset); tiff.put(modelBytes);

        // GPS IFD
        tiff.position(gpsIfdOffset);
        tiff.putShort((short) gpsCount);
        putIfdEntry(tiff, 0x0001, 2, 2, (latRef << 24));                  // GPSLatitudeRef
        putIfdEntry(tiff, 0x0002, 5, 3, latValOffset);                    // GPSLatitude
        putIfdEntry(tiff, 0x0003, 2, 2, (lngRef << 24));                  // GPSLongitudeRef
        putIfdEntry(tiff, 0x0004, 5, 3, lngValOffset);                    // GPSLongitude
        tiff.putInt(0);

        tiff.position(latValOffset);
        putDms(tiff, latDeg, latMin, latSec);
        tiff.position(lngValOffset);
        putDms(tiff, lngDeg, lngMin, lngSec);

        byte[] tiffBytes = tiff.array();
        byte[] exifHeader = new byte[]{'E', 'x', 'i', 'f', 0, 0};
        int segmentLength = 2 + exifHeader.length + tiffBytes.length;

        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(rawJpeg, 0, 2); // SOI (FF D8)
        result.write(0xFF); result.write(0xE1); // APP1
        result.write((segmentLength >> 8) & 0xFF); result.write(segmentLength & 0xFF);
        result.write(exifHeader);
        result.write(tiffBytes);
        result.write(rawJpeg, 2, rawJpeg.length - 2);
        return result.toByteArray();
    }

    private static void putIfdEntry(ByteBuffer buf, int tag, int type, int count, int valueOrOffset) {
        buf.putShort((short) tag).putShort((short) type).putInt(count).putInt(valueOrOffset);
    }

    private static void putDms(ByteBuffer buf, int deg, int min, double sec) {
        buf.putInt(deg).putInt(1);
        buf.putInt(min).putInt(1);
        buf.putInt((int) Math.round(sec * 100)).putInt(100);
    }
}
