package com.smat.backend.config;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.URI;

@Configuration
public class CloudinaryConfig {

    @Bean
    public Cloudinary cloudinary(
            @Value("${CLOUDINARY_URL:}") String url,
            @Value("${CLOUDINARY_CLOUD_NAME:}") String cloudName,
            @Value("${CLOUDINARY_API_KEY:}") String apiKey,
            @Value("${CLOUDINARY_API_SECRET:}") String apiSecret,
            @Value("${smat.media.require-cloudinary:false}") boolean required
    ) {
        boolean separate = !cloudName.isBlank() || !apiKey.isBlank() || !apiSecret.isBlank();
        if (!url.isBlank()) {
            URI uri;
            try {
                uri = URI.create(url.strip());
            } catch (IllegalArgumentException ignored) {
                // The parser exception includes the original URI and its credentials.
                throw invalidConfiguration();
            }
            if (!"cloudinary".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getRawUserInfo() == null || uri.getPort() != -1
                    || !(uri.getPath().isEmpty() || uri.getPath().equals("/"))
                    || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                throw invalidConfiguration();
            }
            String[] credentials = uri.getUserInfo().split(":", 2);
            if (credentials.length != 2) {
                throw invalidConfiguration();
            }
            if (separate && !(cloudName.equals(uri.getHost()) && apiKey.equals(credentials[0])
                    && apiSecret.equals(credentials[1]))) {
                throw new IllegalStateException("Conflicting Cloudinary environment settings");
            }
            cloudName = uri.getHost();
            apiKey = credentials[0];
            apiSecret = credentials[1];
        }
        if ((required || separate || !url.isBlank())
                && !(usable(cloudName) && usable(apiKey) && usable(apiSecret))) {
            throw invalidConfiguration();
        }
        return new Cloudinary(ObjectUtils.asMap("cloud_name", cloudName, "api_key", apiKey,
                "api_secret", apiSecret, "secure", true));
    }

    private static boolean usable(String value) {
        return !value.isBlank() && value.equals(value.strip()) && !value.contains("<")
                && !value.contains(">") && !value.contains("...") && !value.contains("…");
    }

    private static IllegalStateException invalidConfiguration() {
        return new IllegalStateException("Provide a complete Cloudinary credential URL or all three Cloudinary variables");
    }
}
