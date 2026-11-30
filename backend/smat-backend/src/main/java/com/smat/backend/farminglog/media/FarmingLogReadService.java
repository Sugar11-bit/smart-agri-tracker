
package com.smat.backend.farminglog.media;

import com.smat.backend.farminglog.dto.FarmingLogResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class FarmingLogReadService {

    private final JdbcTemplate jdbc;

    private final FarmingLogMediaAccessService access;

    private final Path storageDirectory;

    public FarmingLogReadService(
            JdbcTemplate jdbc,
            FarmingLogMediaAccessService access,
            @Value(
                    "${smat.media.storage-directory:"
                            + "./data/farming-log-photos}"
            ) String storageDirectory
    ) {
        this.jdbc = jdbc;
        this.access = access;

        this.storageDirectory =
                Path.of(storageDirectory)
                        .toAbsolutePath()
                        .normalize();
    }

    public record PhotoItem(
            Long id,
            UUID clientPhotoId,
            String contentType,
            Long fileSize,
            String downloadPath
    ) {}

    public record LocationItem(
            Double latitude,
            Double longitude,
            Double accuracyMeters,
            OffsetDateTime capturedAt
    ) {}

    public record DetailResponse(
            FarmingLogResponse log,
            List<PhotoItem> photos,
            LocationItem location
    ) {}

    private record StoredPhoto(
            String fileName,
            String contentType
    ) {}

    public record PhotoFile(
            Resource resource,
            String contentType
    ) {}

    // API 1: Đọc chi tiết nhật ký.
    public DetailResponse getDetail(
            Jwt jwt,
            Long logId
    ) {
        var log = access.requireWritableLog(
                jwt, logId
        );

        String photoSql = """
            SELECT
                id,
                client_photo_id,
                content_type,
                file_size
            FROM farming_log_photos
            WHERE farming_log_id = ?
            ORDER BY id ASC
            """;

        List<PhotoItem> photos = jdbc.query(
                photoSql,
                (rs, rowNum) -> new PhotoItem(
                        rs.getLong("id"),

                        rs.getObject(
                                "client_photo_id",
                                UUID.class
                        ),

                        rs.getString("content_type"),

                        rs.getLong("file_size"),

                        "/api/v1/me/farming-logs/"
                                + logId
                                + "/photos/"
                                + rs.getLong("id")
                ),
                logId
        );

        String locationSql = """
            SELECT
                latitude,
                longitude,
                accuracy_meters,
                captured_at
            FROM farming_log_locations
            WHERE farming_log_id = ?
            """;

        List<LocationItem> locations = jdbc.query(
                locationSql,
                (rs, rowNum) -> new LocationItem(
                        rs.getDouble("latitude"),

                        rs.getDouble("longitude"),

                        rs.getDouble(
                                "accuracy_meters"
                        ),

                        rs.getObject(
                                "captured_at",
                                OffsetDateTime.class
                        )
                ),
                logId
        );

        return new DetailResponse(
                FarmingLogResponse.from(log),
                photos,
                locations.isEmpty()
                        ? null
                        : locations.get(0)
        );
    }

    // API 2: Đọc nội dung file ảnh.
    public PhotoFile readPhoto(
            Jwt jwt,
            Long logId,
            Long photoId
    ) {
        access.requireWritableLog(jwt, logId);

        String sql = """
            SELECT
                file_name,
                content_type
            FROM farming_log_photos
            WHERE id = ?
              AND farming_log_id = ?
            """;

        List<StoredPhoto> rows = jdbc.query(
                sql,
                (rs, rowNum) -> new StoredPhoto(
                        rs.getString("file_name"),
                        rs.getString("content_type")
                ),
                photoId,
                logId
        );

        if (rows.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Photo not found"
            );
        }

        StoredPhoto photo = rows.get(0);

        if (!"image/jpeg".equals(photo.contentType())
                && !"image/png".equals(
                photo.contentType()
        )) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unsupported stored image type"
            );
        }

        Path candidate = storageDirectory
                .resolve(photo.fileName())
                .normalize();

        if (!candidate.startsWith(storageDirectory)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Invalid storage path"
            );
        }

        try {
            Path realRoot =
                    storageDirectory.toRealPath();

            Path realFile =
                    candidate.toRealPath();

            if (!realFile.startsWith(realRoot)) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Invalid file location"
                );
            }

            if (!Files.isRegularFile(realFile)
                    || !Files.isReadable(realFile)) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Photo file unavailable"
                );
            }

            Resource resource =
                    new FileSystemResource(realFile);

            return new PhotoFile(
                    resource,
                    photo.contentType()
            );

        } catch (IOException ex) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Photo file unavailable"
            );
        }
    }
}
