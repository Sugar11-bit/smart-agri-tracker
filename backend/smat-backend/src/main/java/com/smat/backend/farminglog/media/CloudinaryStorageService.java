package com.smat.backend.farminglog.media;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.cloudinary.utils.ObjectUtils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class CloudinaryStorageService {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryStorageService.class);
    private final Cloudinary cloudinary;

    private final Uploader uploader;

    public CloudinaryStorageService(
            Cloudinary cloudinary
    ) {
        this.cloudinary = cloudinary;
        this.uploader = cloudinary.uploader();
    }

    public boolean isConfigured() {
        return cloudinary.config.cloudName != null && !cloudinary.config.cloudName.isBlank();
    }

    public record UploadResult(String publicId, String secureUrl) {}

    public UploadResult upload(byte[] imageBytes, UUID clientPhotoId, String sha256) {
        String publicId = "smat/farming-logs/" + clientPhotoId + "-" + sha256;
        Map<?, ?> result;
        try {
            result = uploader.upload(imageBytes, ObjectUtils.asMap(
                    "public_id", publicId,
                    "resource_type", "image",
                    "type", "authenticated",
                    "overwrite", false,
                    "return_error", true));
        } catch (IOException ex) {
            log.warn("Cloudinary upload transport failed: photo={}, error={}",
                    clientPhotoId, ex.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Photo storage unreachable");
        } catch (RuntimeException ex) {
            // SDK exception messages can contain signed request parameters.
            log.warn("Cloudinary upload failed: photo={}, SDK error={}",
                    clientPhotoId, ex.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Photo storage request failed");
        }

        if (result != null && result.get("error") instanceof Map<?, ?> error) {
            int status = error.get("http_code") instanceof Number code ? code.intValue() : 0;
            log.warn("Cloudinary upload rejected: photo={}, provider HTTP status={}", clientPhotoId, status);
            var response = status == 420 || status == 429 || status >= 500
                    ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
            throw new ResponseStatusException(response, "Photo storage rejected upload");
        }

        if (result == null || !publicId.equals(result.get("public_id"))) {
            log.warn("Cloudinary did not confirm the expected photo: photo={}", clientPhotoId);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Photo storage confirmation invalid");
        }

        return new UploadResult(publicId, result.get("secure_url") instanceof String url ? url : null);
    }

    public byte[] download(String publicId, String contentType) throws IOException {
        if (!isConfigured()) {
            throw new IOException("Cloudinary is not configured");
        }

        String format = "image/png".equals(contentType) ? "png" : "jpg";
        URI uri;
        try {
            uri = URI.create(cloudinary.privateDownload(
                    publicId, format, ObjectUtils.asMap(
                            "resource_type", "image",
                            "type", "authenticated",
                            "expires_at", Instant.now().plusSeconds(60).getEpochSecond()
                    )));
        } catch (Exception ex) {
            throw new IOException("Could not sign Cloudinary photo download", ex);
        }

        if (!"https".equals(uri.getScheme())) {
            throw new IOException("Cloudinary download requires HTTPS");
        }

        var connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setConnectTimeout(5_000);
        connection.setReadTimeout(10_000);
        connection.setInstanceFollowRedirects(false);
        try {
            int status = connection.getResponseCode();
            if (status == 404) {
                throw new FileNotFoundException("Cloudinary photo not found");
            }
            if (status != 200) {
                throw new IOException("Cloudinary photo download failed: HTTP " + status);
            }
            try (var input = connection.getInputStream()) {
                byte[] bytes = input.readNBytes(5 * 1024 * 1024 + 1);
                if (bytes.length == 0 || bytes.length > 5 * 1024 * 1024) {
                    throw new IOException("Invalid Cloudinary photo size");
                }
                return bytes;
            }
        } finally {
            connection.disconnect();
        }
    }
}
