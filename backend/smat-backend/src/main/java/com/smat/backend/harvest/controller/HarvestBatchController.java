
package com.smat.backend.harvest.controller;

import com.smat.backend.harvest.dto.*;
import com.smat.backend.harvest.service
        .HarvestBatchService;

import com.smat.backend.qc.dto.QcInspectionResponse;
import com.smat.backend.traceability.dto.PublicationResponse;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation
        .AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/me/harvest-batches")
public class HarvestBatchController {

    private final HarvestBatchService service;

    public HarvestBatchController(
            HarvestBatchService service
    ) {

        this.service = service;
    }

    @GetMapping("/available-events")
    public List<HarvestEventResponse> availableEvents(

            @AuthenticationPrincipal Jwt jwt,

            @RequestParam Long productionCycleId

    ) {

        return service.getAvailableEvents(
                jwt,
                productionCycleId
        );
    }

    @PostMapping
    public ResponseEntity<HarvestBatchResponse> create(

            @AuthenticationPrincipal Jwt jwt,

            @Valid @RequestBody
            CreateHarvestBatchRequest request

    ) {

        var result = service.create(jwt, request);

        return ResponseEntity
                .status(result.created() ? 201 : 200)
                .body(result.batch());
    }

    @GetMapping
    public List<HarvestBatchResponse> getBatches(

            @AuthenticationPrincipal Jwt jwt,

            @RequestParam Long productionCycleId

    ) {

        return service.getBatches(
                jwt,
                productionCycleId
        );
    }

    @GetMapping("/{batchId}/inspections")
    public List<QcInspectionResponse> getInspectionHistory(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long batchId
    ) {
        return service.getInspectionHistory(jwt, batchId);
    }

    @GetMapping("/{batchId}")
    public HarvestBatchResponse getDetail(

            @AuthenticationPrincipal Jwt jwt,

            @PathVariable Long batchId

    ) {

        return service.getDetail(jwt, batchId);
    }

    @PutMapping("/{batchId}")
    public HarvestBatchResponse updateDraft(

            @AuthenticationPrincipal Jwt jwt,

            @PathVariable Long batchId,

            @Valid @RequestBody
            UpdateHarvestBatchRequest request

    ) {

        return service.updateDraft(
                jwt,
                batchId,
                request
        );
    }

    @PostMapping("/{batchId}/submit")
    public HarvestBatchResponse submit(

            @AuthenticationPrincipal Jwt jwt,

            @PathVariable Long batchId,

            @Valid @RequestBody
            BatchVersionRequest request

    ) {

        return service.submit(
                jwt,
                batchId,
                request.version()
        );
    }
    @GetMapping("/{batchId}/publication")
    public PublicationResponse getPublication(

            @AuthenticationPrincipal Jwt jwt,

            @PathVariable Long batchId

    ) {

        return service.getPublication(
                jwt,
                batchId
        );
    }
}
