
package com.smat.backend.harvest.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record HarvestEventResponse(

        Long id,

        UUID clientHarvestId,

        Long productionCycleId,

        Long farmerUserId,

        LocalDate harvestDate,

        BigDecimal quantityKg,

        String productForm,

        String notes,

        OffsetDateTime createdAt

) {}
