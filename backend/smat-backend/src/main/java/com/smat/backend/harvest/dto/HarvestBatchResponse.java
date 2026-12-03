
package com.smat.backend.harvest.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record HarvestBatchResponse(

        Long id,

        UUID clientBatchId,

        Long productionCycleId,

        Long farmerUserId,

        String batchCode,

        String batchName,

        String productForm,

        String status,

        Long version,

        BigDecimal totalQuantityKg,

        OffsetDateTime createdAt,

        OffsetDateTime submittedAt,

        List<HarvestEventResponse> events

) {}
