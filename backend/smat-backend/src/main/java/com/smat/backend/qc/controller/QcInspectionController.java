package com.smat.backend.qc.controller;

import com.smat.backend.harvest.dto.HarvestBatchResponse;
import com.smat.backend.qc.dto.QcInspectionRequest;
import com.smat.backend.qc.dto.QcInspectionResponse;
import com.smat.backend.qc.dto.QcReviewResponse;
import com.smat.backend.qc.service.QcInspectionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/qc/harvest-batches")
public class QcInspectionController {
    private final QcInspectionService service;

    public QcInspectionController(QcInspectionService service) {
        this.service = service;
    }

    @GetMapping
    public List<HarvestBatchResponse> getBatches(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long organizationId,
            @RequestParam(required = false) Long plotId
    ) {
        return service.getBatches(jwt, organizationId, plotId);
    }

    @GetMapping("/{batchId}/review")
    public QcReviewResponse getReview(@AuthenticationPrincipal Jwt jwt, @PathVariable Long batchId) {
        return service.getReview(jwt, batchId);
    }

    @PostMapping("/{batchId}/inspections")
    @ResponseStatus(HttpStatus.CREATED)
    public QcInspectionResponse inspect(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long batchId,
            @Valid @RequestBody QcInspectionRequest request
    ) {
        return service.inspect(jwt, batchId, request);
    }

    @GetMapping("/{batchId}/inspections")
    public List<QcInspectionResponse> getHistory(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long batchId
    ) {
        return service.getHistory(jwt, batchId);
    }
}
