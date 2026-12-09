
package com.smat.backend.harvest.service;

import com.smat.backend.harvest.dto.*;
import com.smat.backend.harvest.repository
        .HarvestBatchRepository;

import com.smat.backend.traceability.dto.PublicationResponse;
import com.smat.backend.traceability.repository.TraceabilityRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import com.smat.backend.qc.dto.QcInspectionResponse;
import com.smat.backend.qc.repository.QcInspectionRepository;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Value;

import java.util.*;

@Service
public class HarvestBatchService {

    private final HarvestBatchRepository repository;

    private final HarvestEventService harvestEventService;
    private final QcInspectionRepository inspections;
    private final TraceabilityRepository traceabilityRepository;
    private final String publicBaseUrl;

    public HarvestBatchService(
            HarvestBatchRepository repository,
            HarvestEventService harvestEventService,
            QcInspectionRepository inspections,
            TraceabilityRepository traceabilityRepository,
            @Value("${smat.traceability.public-base-url}") String publicBaseUrl
    ) {

        this.repository = repository;
        this.inspections = inspections;

        this.harvestEventService =
                harvestEventService;
        this.traceabilityRepository = traceabilityRepository;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    public record CreateResult(
            HarvestBatchResponse batch,
            boolean created
    ) {}

    @Transactional(readOnly = true)
    public List<HarvestEventResponse> getAvailableEvents(
            Jwt jwt,
            Long cycleId
    ) {

        Long farmerId =
                harvestEventService
                        .requireFarmerCycleAccess(
                                jwt, cycleId
                        );

        return repository.findAvailableEvents(
                cycleId,
                farmerId
        );
    }

    private String validateEvents(
            Long cycleId,
            Long farmerId,
            List<Long> eventIds,
            Long currentBatchId
    ) {

        if (eventIds == null || eventIds.isEmpty()) {
            throw badRequest(
                    "At least one event is required"
            );
        }

        if (new HashSet<>(eventIds).size()
                != eventIds.size()) {

            throw badRequest(
                    "Duplicate harvest events"
            );
        }

        String productForm = null;

        for (Long eventId : eventIds) {

            var event = repository.findEvent(eventId)
                    .orElseThrow(() ->
                            badRequest(
                                    "Invalid harvest event"
                            )
                    );

            if (!Objects.equals(
                    event.productionCycleId(),
                    cycleId
            )
                    || !Objects.equals(
                    event.farmerUserId(),
                    farmerId
            )) {

                throw badRequest(
                        "Event does not belong to this farmer and cycle"
                );
            }

            var allocatedBatch =
                    repository.findAllocatedBatchId(
                            eventId
                    );

            if (allocatedBatch.isPresent()
                    && !Objects.equals(
                    allocatedBatch.get(),
                    currentBatchId
            )) {

                throw conflict(
                        "Harvest event already allocated"
                );
            }

            if (productForm == null) {

                productForm = event.productForm();

            } else if (!productForm.equals(
                    event.productForm()
            )) {

                throw badRequest(
                        "Events must have the same product form"
                );
            }
        }

        return productForm;
    }

    private String generateBatchCode(UUID clientId) {

        return "HB-" + clientId.toString()
                .replace("-", "")
                .toUpperCase(Locale.ROOT);
    }

    private String resolveBatchName(
            String name,
            UUID clientId
    ) {

        if (name == null || name.isBlank()) {

            return "Lô thu hoạch "
                    + clientId.toString()
                    .substring(0, 8);
        }

        return name.trim();
    }

    private void insertItems(
            Long batchId,
            List<Long> eventIds
    ) {

        try {

            // Thứ tự ổn định khi ghi nhiều Event.
            for (Long eventId :
                    eventIds.stream().sorted().toList()) {

                repository.insertItem(
                        batchId,
                        eventId
                );
            }

        } catch (DataIntegrityViolationException ex) {

            throw conflict(
                    "Harvest event allocation conflict"
            );
        }
    }

    @Transactional
    public CreateResult create(
            Jwt jwt,
            CreateHarvestBatchRequest request
    ) {

        Long cycleId = request.productionCycleId();

        Long farmerId =
                harvestEventService
                        .requireFarmerCycleAccess(
                                jwt, cycleId
                        );

        String code = generateBatchCode(
                request.clientBatchId()
        );

        String name = resolveBatchName(
                request.batchName(),
                request.clientBatchId()
        );

        var existing = repository.findByClientId(
                request.clientBatchId()
        );

        if (existing.isPresent()) {

            return new CreateResult(
                    verifyCreateRetry(
                            existing.get(),
                            farmerId,
                            request,
                            name
                    ),
                    false
            );
        }

        String productForm = validateEvents(
                cycleId,
                farmerId,
                request.harvestEventIds(),
                null
        );

        var inserted = repository.insertBatch(
                request.clientBatchId(),
                cycleId,
                farmerId,
                code,
                name,
                productForm
        );

        if (inserted.isEmpty()) {

            var saved = repository.findByClientId(
                    request.clientBatchId()
            ).orElseThrow(() ->
                    conflict("Batch conflict")
            );

            return new CreateResult(
                    verifyCreateRetry(
                            saved,
                            farmerId,
                            request,
                            name
                    ),
                    false
            );
        }

        var batch = inserted.get();

        insertItems(
                batch.id(),
                request.harvestEventIds()
        );

        return new CreateResult(
                repository.toResponse(batch),
                true
        );
    }

    private HarvestBatchResponse verifyCreateRetry(
            HarvestBatchRepository.BatchRow batch,
            Long farmerId,
            CreateHarvestBatchRequest request,
            String name
    ) {

        if (!Objects.equals(
                batch.farmerUserId(), farmerId)
                || !Objects.equals(
                batch.productionCycleId(),
                request.productionCycleId()
        )) {

            throw conflict("Batch payload conflict");
        }

        var response = repository.toResponse(batch);

        var storedIds = new HashSet<>(
                response.events().stream()
                        .map(HarvestEventResponse::id)
                        .toList()
        );

        var requestIds = new HashSet<>(
                request.harvestEventIds()
        );

        if (!Objects.equals(
                batch.batchName(), name)
                || requestIds.size()
                != request.harvestEventIds().size()
                || !storedIds.equals(requestIds)) {

            throw conflict("Batch payload conflict");
        }

        return response;
    }

    private HarvestBatchRepository.BatchRow requireOwnedBatch(
            Jwt jwt,
            Long batchId,
            boolean lock
    ) {

        var batch = (lock
                ? repository.lockById(batchId)
                : repository.findById(batchId))
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND
                        )
                );

        Long farmerId =
                harvestEventService
                        .requireFarmerCycleAccess(
                                jwt,
                                batch.productionCycleId()
                        );

        if (!Objects.equals(
                batch.farmerUserId(), farmerId
        )) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN
            );
        }

        return batch;
    }

    @Transactional(readOnly = true)
    public List<HarvestBatchResponse> getBatches(
            Jwt jwt,
            Long cycleId
    ) {

        Long farmerId =
                harvestEventService
                        .requireFarmerCycleAccess(
                                jwt, cycleId
                        );

        return repository.findByCycle(
                        cycleId, farmerId
                ).stream()
                .map(repository::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<QcInspectionResponse> getInspectionHistory(Jwt jwt, Long batchId) {
        requireOwnedBatch(jwt, batchId, false);
        return inspections.findHistory(batchId);
    }

    @Transactional(readOnly = true)
    public HarvestBatchResponse getDetail(
            Jwt jwt,
            Long batchId
    ) {

        return repository.toResponse(
                requireOwnedBatch(
                        jwt, batchId, false
                )
        );
    }

    private void requireDraftVersion(
            HarvestBatchRepository.BatchRow batch,
            Long version
    ) {

        if (!"DRAFT".equals(batch.status()) && !"NEEDS_REVISION".equals(batch.status())) {
            throw conflict("Batch is not editable");
        }

        if (!Objects.equals(
                batch.version(), version
        )) {

            throw conflict(
                    "Batch changed. Reload data"
            );
        }
    }

    @Transactional
    public HarvestBatchResponse updateDraft(
            Jwt jwt,
            Long batchId,
            UpdateHarvestBatchRequest request
    ) {

        var batch = requireOwnedBatch(
                jwt, batchId, true
        );

        requireDraftVersion(
                batch,
                request.version()
        );

        String productForm = validateEvents(
                batch.productionCycleId(),
                batch.farmerUserId(),
                request.harvestEventIds(),
                batchId
        );

        repository.deleteItems(batchId);

        insertItems(
                batchId,
                request.harvestEventIds()
        );

        int updated = repository.updateDraft(
                batchId,
                request.batchName().trim(),
                productForm,
                request.version()
        );

        if (updated != 1) {
            throw conflict("Batch update conflict");
        }

        return repository.toResponse(
                repository.findById(batchId)
                        .orElseThrow()
        );
    }

    @Transactional
    public HarvestBatchResponse submit(
            Jwt jwt,
            Long batchId,
            Long version
    ) {

        var batch = requireOwnedBatch(
                jwt, batchId, true
        );

        // Cho phép gửi lại nếu lần submit trước
        // đã thành công nhưng client mất response.
        if ("SUBMITTED".equals(batch.status())
                && batch.version() == version + 1) {

            return repository.toResponse(batch);
        }

        requireDraftVersion(batch, version);

        var events = repository.findBatchEvents(batchId);

        String productForm = validateEvents(
                batch.productionCycleId(),
                batch.farmerUserId(),
                events.stream()
                        .map(HarvestEventResponse::id)
                        .toList(),
                batchId
        );

        if (!Objects.equals(
                productForm, batch.productForm()
        )) {

            throw conflict("Invalid batch product form");
        }

        int updated = repository.submit(
                batchId, version
        );

        if (updated != 1) {
            throw conflict("Batch submit conflict");
        }

        return repository.toResponse(
                repository.findById(batchId)
                        .orElseThrow()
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

    private ResponseStatusException badRequest(
            String message
    ) {

        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                message
        );
    }

    @Transactional(readOnly = true)
    public PublicationResponse getPublication(
            Jwt jwt,
            Long batchId
    ) {

        var batch = requireOwnedBatch(
                jwt,
                batchId,
                false
        );

        var publication =
                traceabilityRepository
                        .findLatest(batchId)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Publication not found"
                                )
                        );

        var token =
                traceabilityRepository
                        .findToken(batchId)
                        .orElseThrow();

        return new PublicationResponse(

                batchId,

                publication.id(),

                publication.version(),

                publication.status(),

                batch.version(),

                token,

                publicBaseUrl + "/trace/" + token,

                publication.publishedAt()
        );
    }

}
