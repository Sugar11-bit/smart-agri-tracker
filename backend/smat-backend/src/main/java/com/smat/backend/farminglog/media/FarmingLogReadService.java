
package com.smat.backend.farminglog.media;

import com.smat.backend.farminglog.dto.FarmingLogResponse;

import com.smat.backend.farminglog.repository.FarmingLogRepository;
import com.smat.backend.pesticide.dto.PesticideApplicationResponse;
import com.smat.backend.pesticide.service.PesticideApplicationService;
import com.smat.backend.qc.dto.QcPhiAssessment;
import com.smat.backend.qc.service.QcAccessService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.FileNotFoundException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class FarmingLogReadService {

    private final JdbcTemplate jdbc;

    private final FarmingLogMediaAccessService access;

    private final Path storageDirectory;
    private final QcAccessService qcAccess;
    private final FarmingLogRepository logRepository;
    private final PesticideApplicationService pesticideService;
    private final CloudinaryStorageService cloudinaryStorageService;

    public FarmingLogReadService(
            JdbcTemplate jdbc,
            FarmingLogMediaAccessService access,
            @Value(
                    "${smat.media.storage-directory:"
                            + "./data/farming-log-photos}"
            ) String storageDirectory,
            QcAccessService qcAccess,
            FarmingLogRepository logRepository,
            PesticideApplicationService pesticideService,
            CloudinaryStorageService cloudinaryStorageService
    ) {
        this.jdbc = jdbc;
        this.access = access;

        this.storageDirectory =
                Path.of(storageDirectory)
                        .toAbsolutePath()
                        .normalize();
        this.qcAccess = qcAccess;
        this.logRepository = logRepository;
        this.pesticideService = pesticideService;
        this.cloudinaryStorageService = cloudinaryStorageService;
    }

    private DetailResponse loadDetail(
            FarmingLogResponse logResponse,
            Long logId,
            String apiPrefix
    ) {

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

                        apiPrefix
                                + "/"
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
                logResponse,
                photos,
                locations.isEmpty()
                        ? null
                        : locations.get(0)
        );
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

    public record QcDetailResponse(
            FarmingLogResponse log,
            List<PhotoItem> photos,
            LocationItem location,
            List<PesticideApplicationResponse> pesticideApplications,
            QcPhiAssessment phiAssessment
    ) {}

    private record StoredPhoto(
            String fileName,
            String contentType,
            String cloudPublicId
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

        return loadDetail(
                FarmingLogResponse.from(log), logId,
                "/api/v1/me/farming-logs"
        );
    }

    public QcDetailResponse getQcDetail(
            Jwt jwt, Long logId, LocalDate harvestDate, boolean referencesVerified
    ) {
        qcAccess.requireReadableLog(jwt, logId);
        var log = logRepository.findById(logId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Farming log not found")
        );
        var detail = loadDetail(
                FarmingLogResponse.from(log), logId,
                "/api/v1/qc/farming-logs"
        );
        var applications = pesticideService.findByLogId(logId);
        var assessment = QcPhiAssessment.evaluate(
                detail.log().activityType(),
                detail.log().activityDate(),
                applications,
                harvestDate,
                referencesVerified
        );
        return new QcDetailResponse(
                detail.log(), detail.photos(), detail.location(), applications, assessment
        );
    }

    // API 2: Đọc nội dung file ảnh.
    public PhotoFile readPhoto(
            Jwt jwt,
            Long logId,
            Long photoId
    ) {
        access.requireWritableLog(jwt, logId);
        return loadPhoto(logId, photoId);
    }

    public PhotoFile readQcPhoto(Jwt jwt, Long logId, Long photoId) {
        qcAccess.requireReadableLog(jwt, logId);
        return loadPhoto(logId, photoId);
    }

    public PhotoFile readPublishedPhoto(UUID token, long photoId) {
        List<Long> logIds = jdbc.queryForList("""
                SELECT photo.farming_log_id
                FROM qr_codes qr
                JOIN harvest_batches b ON b.id = qr.harvest_batch_id
                JOIN LATERAL (
                    SELECT status, public_snapshot FROM traceability_publications
                    WHERE harvest_batch_id = b.id
                    ORDER BY publication_version DESC LIMIT 1
                ) pub ON pub.status = 'PUBLISHED'
                JOIN farming_log_photos photo ON photo.id = ?
                WHERE qr.public_token = ? AND b.status = 'PUBLISHED'
                  AND pub.public_snapshot @> jsonb_build_object(
                    'includeApprovedPhotos', true, 'timeline', jsonb_build_array(
                        jsonb_build_object('photos', jsonb_build_array(jsonb_build_object('id', photo.id)))))
                """, Long.class, photoId, token);
        if (logIds.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return loadPhoto(logIds.get(0), photoId);
    }

    private PhotoFile loadPhoto(Long logId, Long photoId) {
        String sql = """
            SELECT
                file_name,
                content_type,
                cloud_public_id
            FROM farming_log_photos
            WHERE id = ?
              AND farming_log_id = ?
            """;

        List<StoredPhoto> rows = jdbc.query(
                sql,
                (rs, rowNum) -> new StoredPhoto(
                        rs.getString("file_name"),
                        rs.getString("content_type"),
                        rs.getString("cloud_public_id")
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

        if (photo.cloudPublicId() != null) {
            try {
                byte[] bytes = cloudinaryStorageService.download(
                        photo.cloudPublicId(), photo.contentType()
                );
                return new PhotoFile(new ByteArrayResource(bytes), photo.contentType());
            } catch (FileNotFoundException ex) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Photo file unavailable");
            } catch (IOException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Photo storage unavailable", ex);
            }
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
