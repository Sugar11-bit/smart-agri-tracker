package com.smat.backend.farminglog.media;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;

import org.springframework.stereotype.Service;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class CloudinaryStorageService {

    private final Cloudinary cloudinary;

    public CloudinaryStorageService(
            Cloudinary cloudinary
    ) {
        this.cloudinary = cloudinary;
    }

    public boolean isConfigured() {
        return cloudinary.config.cloudName != null && !cloudinary.config.cloudName.isBlank();
    }

    public record UploadResult(

            String publicId,

            String secureUrl

    ) {}

    public UploadResult upload(

            byte[] imageBytes,

            UUID clientPhotoId,

            String sha256

    ) throws IOException {

        String publicId =
                "smat/farming-logs/"
                        + clientPhotoId
                        + "-"
                        + sha256;

        Map<?, ?> result =
                cloudinary.uploader().upload(

                        imageBytes,

                        ObjectUtils.asMap(

                                "public_id", publicId,

                                "resource_type", "image",
                                "type", "authenticated",

                                "overwrite", false
                        )
                );

        if (!(result.get("public_id") instanceof String storedId)
                || !publicId.equals(storedId)) {
            throw new IOException("Cloudinary did not confirm the uploaded asset");
        }

        return new UploadResult(

                storedId,

                result.get("secure_url") instanceof String url ? url : null
        );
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
