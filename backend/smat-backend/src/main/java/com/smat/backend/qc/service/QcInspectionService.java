
package com.smat.backend.qc.service;

import com.smat.backend.harvest.dto.HarvestBatchResponse;

import com.smat.backend.harvest.repository
        .HarvestBatchRepository;

import com.smat.backend.qc.dto.*;

import com.smat.backend.qc.repository
        .QcInspectionRepository;

import com.smat.backend.pesticide.service
        .HarvestEligibilityService.Status;

import com.smat.backend.traceability.repository.TraceabilityOriginRepository;
import tools.jackson.databind.ObjectMapper;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.*;

@Service
public class QcInspectionService {

    private final QcBatchAccessService access;

    private final HarvestBatchRepository batches;

    private final QcInspectionRepository inspections;

    private final QcPhiEvaluationService phiService;

    private final PlotEvidenceLock evidenceLock;

    private final JdbcTemplate jdbc;

    private final ObjectMapper mapper;
    private final TraceabilityOriginRepository originRepository;

    public QcInspectionService(

            QcBatchAccessService access,

            HarvestBatchRepository batches,

            QcInspectionRepository inspections,

            QcPhiEvaluationService phiService,

            PlotEvidenceLock evidenceLock,

            JdbcTemplate jdbc,

            ObjectMapper mapper,
            TraceabilityOriginRepository originRepository

    ) {

        this.access = access;
        this.batches = batches;
        this.inspections = inspections;

        this.phiService = phiService;
        this.evidenceLock = evidenceLock;

        this.jdbc = jdbc;
        this.mapper = mapper;
        this.originRepository = originRepository;
    }

    @Transactional(readOnly = true)
    public List<HarvestBatchResponse> getBatches(
            Jwt jwt, Long organizationId, Long plotId
    ) {

        return access.findAssignedBatchIds(jwt, organizationId, plotId)

                .stream()

                .flatMap(id -> batches.findById(id).stream())

                .map(batches::toResponse)

                .toList();
    }

    private String json(Object value) {

        try {

            return mapper.writeValueAsString(value);

        } catch (Exception ex) {

            throw new IllegalStateException(
                    "Cannot serialize evidence", ex
            );
        }
    }

    private String hash(String value) {

        try {

            var digest =
                    MessageDigest.getInstance("SHA-256");

            return HexFormat.of().formatHex(
                    digest.digest(
                            value.getBytes(
                                    StandardCharsets.UTF_8
                            )
                    )
            );

        } catch (Exception ex) {

            throw new IllegalStateException(ex);
        }
    }

    private List<Map<String, Object>> loadLogs(

            QcBatchAccessService.BatchScope scope,

            LocalDate latestHarvest

    ) {

        return jdbc.queryForList("""
            SELECT

                l.id,
                l.planting_id,
                l.production_cycle_id,
                l.activity_type,
                l.activity_date,
                l.notes,

                (
                    SELECT COALESCE(
                        jsonb_agg(
                            jsonb_build_object(
                                'id', p.id,
                                'sha256', p.sha256,
                                'contentType', p.content_type,
                                'fileSize', p.file_size
                            )
                            ORDER BY p.id
                        ),
                        '[]'::jsonb
                    )
                    FROM farming_log_photos p
                    WHERE p.farming_log_id = l.id
                )::text AS photos,

                (
                    SELECT jsonb_build_object(
                        'latitude', g.latitude,
                        'longitude', g.longitude,
                        'accuracyMeters', g.accuracy_meters,
                        'capturedAt', g.captured_at
                    )
                    FROM farming_log_locations g
                    WHERE g.farming_log_id = l.id
                )::text AS location

            FROM farming_logs l

            WHERE l.organization_id = ?
              AND l.plot_id = ?

              AND (
                  l.planting_id = ?
                  OR l.planting_id IS NULL
              )

              AND l.activity_date <= ?

            ORDER BY l.activity_date, l.id
            """,

                scope.organizationId(),
                scope.plotId(),
                scope.plantingId(),
                latestHarvest
        );
    }

    @Transactional
    public QcReviewResponse loadCurrentEvidenceForPublication(
            Jwt jwt,
            Long batchId
    ) {

        var scope = access.requireAccess(jwt, batchId);

        evidenceLock.lock(scope.plotId());

        var row = batches.lockById(batchId)
                .orElseThrow();

        scope = access.requireAccess(jwt, batchId);

        if (!"APPROVED".equals(row.status())) {

            throw conflict(
                    "Batch is not APPROVED"
            );
        }

        return buildReview(row, scope);
    }

    private QcReviewResponse buildReview(HarvestBatchRepository.BatchRow row, QcBatchAccessService.BatchScope scope) {

        var batch = batches.toResponse(row);

        LocalDate latestHarvest = batch.events()

                .stream()

                .map(event -> event.harvestDate())

                .max(LocalDate::compareTo)

                .orElseThrow(() -> conflict(
                        "Batch does not contain harvest events"
                ));

        var logs = loadLogs(
                scope, latestHarvest
        );

        var applications =
                phiService.loadApplications(
                        scope, latestHarvest
                );

        // Dùng cấu trúc có thứ tự ổn định để tạo hash.
        var evidence = new LinkedHashMap<String, Object>();

        evidence.put("batch", batch);
        evidence.put("logs", logs);
        evidence.put("applications", applications);
        var origin = originRepository.findByBatchId(scope.batchId());
        evidence.put("origin", origin);

        String token = hash(json(evidence));

        return new QcReviewResponse(

                batch,

                scope.organizationId(),
                scope.plotId(),

                logs,
                applications,

                token,
                origin
        );
    }

    @Transactional
    public QcReviewResponse getReview(

            Jwt jwt,
            Long batchId

    ) {

        var scope = access.requireAccess(
                jwt, batchId
        );

        evidenceLock.lock(scope.plotId());

        var row = batches.lockById(batchId)
                .orElseThrow();

        scope = access.requireAccess(jwt, batchId);

        if (!"SUBMITTED".equals(row.status())) {

            throw conflict(
                    "Batch is not awaiting inspection"
            );
        }

        return buildReview(row, scope);
    }

    @Transactional
    public QcInspectionResponse inspect(

            Jwt jwt,

            Long batchId,

            QcInspectionRequest request

    ) {

        var scope = access.requireAccess(
                jwt, batchId
        );

        evidenceLock.lock(scope.plotId());

        var row = batches.lockById(batchId)
                .orElseThrow();

        // Kiểm tra lại quyền sau khi lấy lock.
        scope = access.requireAccess(jwt, batchId);

        if (!"SUBMITTED".equals(row.status())) {

            throw conflict(
                    "Batch is not awaiting inspection"
            );
        }

        if (!Objects.equals(
                row.version(),
                request.version()
        )) {

            throw conflict(
                    "Batch version changed"
            );
        }

        var review = buildReview(row, scope);

        if (!review.evidenceToken().equals(
                request.evidenceToken()
        )) {

            throw conflict(
                    "Evidence changed. Reload review"
            );
        }

        var validIds = new HashSet<Long>();

        for (var application : review.applications()) {

            if (application.applicationId() != null) {

                validIds.add(
                        application.applicationId()
                );
            }
        }

        if (!validIds.containsAll(
                request.verifiedApplicationIds()
        )) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid verified application IDs"
            );
        }

        var evaluation = phiService.evaluate(

                review.batch(),

                review.applications(),

                request.verifiedApplicationIds(),

                request.historyConfirmed()
        );

        if ("APPROVED".equals(request.decision())

                && evaluation.status() != Status.PASS) {

            throw conflict(
                    "PHI or evidence requirements are not met"
            );
        }

        var snapshot = new LinkedHashMap<String, Object>();

        snapshot.put("review", review);

        snapshot.put(
                "verifiedApplicationIds",

                request.verifiedApplicationIds()
                        .stream().sorted().toList()
        );

        snapshot.put(
                "historyConfirmed",
                request.historyConfirmed()
        );

        snapshot.put("evaluation", evaluation);

        var result = inspections.insert(

                batchId,

                scope.membershipId(),

                row.version(),

                request.decision(),

                evaluation.status().name(),

                request.historyConfirmed(),

                request.notes().trim(),

                json(snapshot)
        );

        int updated = inspections.updateBatchStatus(

                batchId,
                row.version(),
                request.decision()
        );

        if (updated != 1) {

            throw conflict(
                    "Batch status update failed"
            );
        }

        return result;
    }

    @Transactional(readOnly = true)
    public List<QcInspectionResponse> getHistory(
            Jwt jwt,
            Long batchId
    ) {

        access.requireAccess(jwt, batchId);

        return inspections.findHistory(batchId);
    }

    private ResponseStatusException conflict(
            String message
    ) {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                message
        );
    }
}
