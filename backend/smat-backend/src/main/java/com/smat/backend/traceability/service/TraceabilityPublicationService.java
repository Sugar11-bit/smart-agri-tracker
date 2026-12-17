
package com.smat.backend.traceability.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import com.smat.backend.harvest.repository
        .HarvestBatchRepository;

import com.smat.backend.qc.repository
        .QcInspectionRepository;

import com.smat.backend.qc.service
        .QcBatchAccessService;

import com.smat.backend.qc.service
        .QcInspectionService;

import com.smat.backend.qc.service
        .PlotEvidenceLock;

import com.smat.backend.qc.dto.QcReviewResponse;

import com.smat.backend.traceability.dto.*;

import com.smat.backend.traceability.repository
        .TraceabilityRepository;

import com.smat.backend.traceability.repository.TraceabilityOriginRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Service
public class TraceabilityPublicationService {
    private static final List<String> PUBLIC_ORIGIN_FIELDS =
            List.of("cropName", "farmName", "plotName", "varietyName", "cycleName");

    private final TraceabilityRepository repository;

    private final HarvestBatchRepository batches;
    private final TraceabilityOriginRepository origins;

    private final QcInspectionRepository inspections;

    private final QcBatchAccessService access;

    private final QcInspectionService inspectionService;

    private final PlotEvidenceLock evidenceLock;

    private final ObjectMapper mapper;

    private final String publicBaseUrl;

    public TraceabilityPublicationService(

            TraceabilityRepository repository,

            HarvestBatchRepository batches,
            TraceabilityOriginRepository origins,

            QcInspectionRepository inspections,

            QcBatchAccessService access,

            QcInspectionService inspectionService,

            PlotEvidenceLock evidenceLock,

            ObjectMapper mapper,

            @Value(
                    "${smat.traceability.public-base-url}"
            )
            String publicBaseUrl

    ) {

        this.repository = repository;
        this.batches = batches;
        this.origins = origins;
        this.inspections = inspections;

        this.access = access;
        this.inspectionService = inspectionService;
        this.evidenceLock = evidenceLock;

        this.mapper = mapper;

        this.publicBaseUrl =
                publicBaseUrl.replaceAll("/+$", "");
    }

    public record PublishResult(
            PublicationResponse publication,
            boolean created
    ) {}

    private JsonNode parse(String value) {

        try {

            return mapper.readTree(value);

        } catch (Exception ex) {

            throw new IllegalStateException(
                    "Cannot read snapshot", ex
            );
        }
    }

    private String json(Object value) {

        try {

            return mapper.writeValueAsString(value);

        } catch (Exception ex) {

            throw new IllegalStateException(
                    "Cannot serialize snapshot", ex
            );
        }
    }

    private void verifyEvidence(
            QcReviewResponse current,
            JsonNode approvedSnapshot
    ) {

        JsonNode approvedReview =
                approvedSnapshot.path("review");

        if (!approvedReview.isObject()
                || !approvedReview.path("batch").isObject()
                || !approvedReview.path("logs").isArray()
                || !approvedReview.path("applications").isArray()) {

            throw conflict(
                    "Approved snapshot is incomplete"
            );
        }

        // Chuyển cả hai hồ sơ sang JSON tree.
        JsonNode currentReview =
                parse(json(current));

        ObjectNode currentBatch =
                (ObjectNode)
                        currentReview.path("batch");

        JsonNode approvedBatch =
                approvedReview.path("batch");

        // Status và version đã thay đổi
        // hợp lệ sau quyết định QC.
        currentBatch.set(
                "status",
                approvedBatch.path("status")
        );

        currentBatch.set(
                "version",
                approvedBatch.path("version")
        );

        if (!sameJson(
                currentBatch,
                approvedBatch
        )

                || !sameJson(
                currentReview.path("logs"),
                approvedReview.path("logs")
        )

                || !sameJson(
                currentReview.path("applications"),
                approvedReview.path("applications")
        )

                || !sameJson(
                currentReview.path("organizationId"),
                approvedReview.path("organizationId")
        )

                || !sameJson(
                currentReview.path("plotId"),
                approvedReview.path("plotId")
        )) {

            throw conflict(
                    "Evidence changed. Reinspection required"
            );
        }
    }

    private boolean sameJson(
            JsonNode a,
            JsonNode b
    ) {

        // JSONB có thể thay đổi cách biểu diễn
        // các giá trị số sau khi lưu PostgreSQL.
        if (a.isNumber() && b.isNumber()) {

            return a.decimalValue().compareTo(
                    b.decimalValue()
            ) == 0;
        }

        if (a.isObject() && b.isObject()) {

            if (a.size() != b.size()) return false;

            var names = a.propertyNames().iterator();

            while (names.hasNext()) {

                String name = names.next();

                if (!b.has(name)
                        || !sameJson(
                        a.get(name),
                        b.get(name)
                )) {

                    return false;
                }
            }

            return true;
        }

        if (a.isArray() && b.isArray()) {

            if (a.size() != b.size()) return false;

            for (int i = 0; i < a.size(); i++) {

                if (!sameJson(
                        a.get(i),
                        b.get(i)
                )) {

                    return false;
                }
            }

            return true;
        }

        return a.equals(b);
    }

    String createPublicSnapshot(
            JsonNode approvedSnapshot, boolean includeApprovedPhotos
    ) {

        JsonNode review =
                approvedSnapshot.path("review");

        JsonNode batch = review.path("batch");

        ObjectNode result =
                mapper.createObjectNode();

        result.put("schemaVersion", 1);
        var origin = review.path("origin");
        if (origin.isObject()) {
            for (String field : PUBLIC_ORIGIN_FIELDS) {
                String value = origin.path(field).asString("");
                result.put(field, value.isBlank() ? null : value);
            }
        }
        result.put("includeApprovedPhotos", includeApprovedPhotos);

        result.set(
                "batchCode",
                batch.path("batchCode")
        );

        result.set(
                "productForm",
                batch.path("productForm")
        );

        result.set(
                "totalQuantityKg",
                batch.path("totalQuantityKg")
        );

        // Không tự động công khai tên lô tự do,
        // ghi chú hay dữ liệu nhận dạng cá nhân.

        var harvests =
                result.putArray("harvests");

        for (JsonNode event : batch.path("events")) {

            var item = harvests.addObject();

            item.set(
                    "harvestDate",
                    event.path("harvestDate")
            );

            item.set(
                    "quantityKg",
                    event.path("quantityKg")
            );
        }

        var timeline =
                result.putArray("timeline");

        for (JsonNode log : review.path("logs")) {

            var item = timeline.addObject();

            item.set(
                    "date",
                    log.path("activity_date")
            );

            item.set(
                    "activityType",
                    log.path("activity_type")
            );
            if (includeApprovedPhotos) {
                var photos = log.path("photos");
                // JDBC supplies the inspection photo aggregate as JSON text.
                if (photos.isString()) photos = parse(photos.asString());
                if (!photos.isArray()) throw conflict("Approved photo list is incomplete");
                var publicPhotos = item.putArray("photos");
                for (var photo : photos) {
                    var id = photo.path("id");
                    if (!id.isIntegralNumber() || !id.canConvertToLong() || id.asLong() <= 0) {
                        throw conflict("Approved photo identifier is invalid");
                    }
                    publicPhotos.addObject().put("id", id.asLong());
                }
            }
        }

        result.put(
                "inspectionStatus",
                "APPROVED"
        );

        return json(result);
    }

    private PublicationResponse toResponse(
            TraceabilityRepository.PublicationRow row,
            Long batchVersion
    ) {

        UUID token = repository.findToken(
                row.batchId()
        ).orElseThrow();

        return new PublicationResponse(

                row.batchId(),

                row.id(),

                row.version(),

                row.status(),

                batchVersion,

                token,

                publicBaseUrl + "/trace/" + token,

                row.publishedAt()
        );
    }

    @Transactional
    public PublishResult publish(

            Jwt jwt,

            Long batchId,

            Long version,
            boolean includeApprovedPhotos

    ) {

        var scope = access.requireAccess(
                jwt, batchId
        );

        evidenceLock.lock(scope.plotId());

        var batch = batches.lockById(batchId)
                .orElseThrow();

        scope = access.requireAccess(jwt, batchId);

        // Retry khi lần publish trước đã thành công.
        if ("PUBLISHED".equals(batch.status())) {

            var active = repository.findActive(
                    batchId
            ).orElseThrow(() ->
                    conflict("Publication is missing")
            );

            if (Objects.equals(
                    batch.version(), version
            )
                    || batch.version() == version + 1) {

                if (parse(active.snapshot()).path("includeApprovedPhotos").asBoolean(false) != includeApprovedPhotos) {
                    throw conflict("Publication already exists with different photo visibility");
                }
                return new PublishResult(

                        toResponse(
                                active,
                                batch.version()
                        ),

                        false
                );
            }

            throw conflict(
                    "Batch version changed"
            );
        }

        if (!"APPROVED".equals(batch.status())
                || !Objects.equals(
                batch.version(), version
        )) {

            throw conflict(
                    "Batch is not approved or version changed"
            );
        }

        var approval = inspections.findLatestApproval(
                batchId
        ).orElseThrow(() ->
                conflict(
                        "Valid approval not found"
                )
        );

        if (batch.version()
                != approval.batchVersion() + 1) {

            throw conflict(
                    "Approval version is no longer valid"
            );
        }

        var current =
                inspectionService
                        .loadCurrentEvidenceForPublication(
                                jwt, batchId
                        );

        JsonNode approvedSnapshot =
                parse(approval.snapshot());

        verifyEvidence(
                current,
                approvedSnapshot
        );

        String publicSnapshot =
                createPublicSnapshot(
                        approvedSnapshot, includeApprovedPhotos
                );

        int publicationVersion =
                repository.nextVersion(
                        batchId
                );

        repository.supersedeActive(
                batchId
        );

        var publication = repository.insert(

                batchId,

                approval.inspectionId(),

                publicationVersion,

                scope.membershipId(),

                publicSnapshot
        );

        repository.getOrCreateToken(
                batchId
        );

        int updated =
                repository.markBatchPublished(
                        batchId,
                        version
                );

        if (updated != 1) {

            throw conflict(
                    "Publication update failed"
            );
        }

        return new PublishResult(

                toResponse(
                        publication,
                        version + 1
                ),

                true
        );
    }

    @Transactional(readOnly = true)
    public PublicationResponse getPublication(
            Jwt jwt,
            Long batchId
    ) {

        access.requireAccess(jwt, batchId);

        var batch = batches.findById(batchId)
                .orElseThrow();

        var publication = repository.findLatest(
                batchId
        ).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Publication not found"
                )
        );

        return toResponse(
                publication,
                batch.version()
        );
    }

    @Transactional
    public PublicationResponse revoke(

            Jwt jwt,
            Long batchId,
            RevokeRequest request

    ) {

        var scope = access.requireAccess(
                jwt, batchId
        );

        evidenceLock.lock(scope.plotId());

        var batch = batches.lockById(batchId)
                .orElseThrow();

        access.requireAccess(jwt, batchId);

        if (!"PUBLISHED".equals(batch.status())
                || !Objects.equals(
                batch.version(),
                request.version()
        )) {

            throw conflict(
                    "Batch state or version changed"
            );
        }

        var publication = repository.findActive(
                batchId
        ).orElseThrow(() ->
                conflict("Active publication not found")
        );

        if (repository.revoke(
                publication.id(),
                request.reason().trim()
        ) != 1

                || repository.reopenBatch(
                batchId,
                request.version()
        ) != 1) {

            throw conflict(
                    "Cannot revoke publication"
            );
        }

        return toResponse(

                repository.findLatest(batchId)
                        .orElseThrow(),

                request.version() + 1
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPublicTrace(
            UUID token
    ) {

        Long batchId = repository.findBatchIdByToken(
                token
        ).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Traceability record not found"
                )
        );

        var publication = repository.findLatest(
                batchId
        ).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND
                )
        );

        if (!"PUBLISHED".equals(
                publication.status()
        )) {

            return Map.of(
                    "status", publication.status(),
                    "available", false
            );
        }

        var batch = batches.findById(batchId)
                .orElseThrow();

        if (!"PUBLISHED".equals(batch.status())) {

            return Map.of(
                    "status", "UNAVAILABLE",
                    "available", false
            );
        }

        ObjectNode data = (ObjectNode) parse(publication.snapshot());
        if (PUBLIC_ORIGIN_FIELDS.stream().anyMatch(field -> !data.has(field))) {
            // Supply missing fields for legacy snapshots without changing stored publications.
            JsonNode origin = mapper.valueToTree(origins.findByBatchId(batchId));
            for (String field : PUBLIC_ORIGIN_FIELDS) {
                if (!data.has(field)) {
                    String value = origin.path(field).asString("");
                    data.put(field, value.isBlank() ? null : value);
                }
            }
        }

        return Map.of(

                "status", "PUBLISHED",

                "available", true,

                "publicationVersion",
                publication.version(),

                "publishedAt",
                publication.publishedAt(),

                "data",
                data
        );
    }

    private ResponseStatusException conflict(
            String message
    ) {

        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                message
        );
    }
    @Transactional
    public void requestReinspection(

            Jwt jwt,
            Long batchId,
            Long version

    ) {

        var scope = access.requireAccess(
                jwt, batchId
        );

        evidenceLock.lock(scope.plotId());

        var batch = batches.lockById(batchId)
                .orElseThrow();

        access.requireAccess(jwt, batchId);

        if (!"APPROVED".equals(batch.status())
                || !Objects.equals(
                batch.version(), version
        )) {

            throw conflict(
                    "Batch cannot be reopened"
            );
        }

        if (repository.reopenBatch(
                batchId, version
        ) != 1) {

            throw conflict(
                    "Cannot reopen batch"
            );
        }
    }
}
