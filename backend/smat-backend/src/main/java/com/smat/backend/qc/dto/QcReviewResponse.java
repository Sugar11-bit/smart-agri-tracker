package com.smat.backend.qc.dto;

import com.smat.backend.harvest.dto.HarvestBatchResponse;
import com.smat.backend.qc.service.QcPhiEvaluationService.ApplicationRow;
import com.smat.backend.traceability.repository.TraceabilityOriginRepository;

import java.util.List;
import java.util.Map;

public record QcReviewResponse(
        HarvestBatchResponse batch,
        Long organizationId,
        Long plotId,
        List<Map<String, Object>> logs,
        List<ApplicationRow> applications,
        String evidenceToken,
        TraceabilityOriginRepository.OriginRow origin
        ) {}
