package com.smat.backend.traceability.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import tools.jackson.databind.ObjectMapper;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class PublicPhotoPreviewTests {
    @Test
    void publishedSnapshotIncludesOnlyOptedInPhotoIdsFromApprovedReview() {
        var mapper = new ObjectMapper();
        var service = new TraceabilityPublicationService(null, null, null, null, null, null,
                null, mapper, "https://test.invalid");
        var approved = mapper.createObjectNode();
        var review = approved.putObject("review");
        review.putObject("batch").put("batchCode", "test").put("productForm", "FRESH").put("totalQuantityKg", 1);
        review.putObject("origin").put("cropName", "Xoài").put("farmName", "Farm A")
                .put("plotName", "Plot A").put("varietyName", "Variety A").put("cycleName", "Cycle A")
                .put("internalNote", "private");
        var log = review.putArray("logs").addObject();
        log.put("photos", "[{\"id\":27,\"sha256\":\"private\",\"fileSize\":123}]");
        log.put("activity_date", "2026-12-12").put("activity_type", "WATERING").put("notes", "private");
        var published = mapper.readTree(service.createPublicSnapshot(approved, true));
        assertEquals("Xoài", published.path("cropName").asString());
        assertEquals("Farm A", published.path("farmName").asString());
        assertEquals("Plot A", published.path("plotName").asString());
        assertEquals("Variety A", published.path("varietyName").asString());
        assertEquals("Cycle A", published.path("cycleName").asString());
        assertEquals(mapper.readTree("[{\"id\":27}]"), published.at("/timeline/0/photos"));
        assertFalse(published.toString().contains("private"));
        assertTrue(mapper.readTree(service.createPublicSnapshot(approved, false))
                .at("/timeline/0/photos").isMissingNode());
    }

    @Test
    void stripsSourceCommentAndLimitsDimensions() throws Exception {
        var jpeg = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1602, 30, BufferedImage.TYPE_INT_RGB), "jpeg", jpeg);
        byte[] bytes = jpeg.toByteArray();
        byte[] location = "GPS: test private metadata".getBytes(StandardCharsets.US_ASCII);
        var tagged = new ByteArrayOutputStream();
        tagged.write(bytes, 0, 2);
        tagged.write(new byte[] {(byte) 0xff, (byte) 0xfe, 0, (byte) (location.length + 2)});
        tagged.write(location);
        tagged.write(bytes, 2, bytes.length - 2);

        byte[] preview = PublicPhotoPreview.create(new ByteArrayResource(tagged.toByteArray()));
        assertFalse(new String(preview, StandardCharsets.ISO_8859_1).contains("private metadata"));
        assertEquals(801, ImageIO.read(new ByteArrayInputStream(preview)).getWidth());
    }
}
