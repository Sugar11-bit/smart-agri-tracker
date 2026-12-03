
package com.smat.backend.harvest.dto;

import jakarta.validation.constraints.*;

import java.util.List;
import java.util.UUID;

public record CreateHarvestBatchRequest(

        @NotNull
        UUID clientBatchId,

        @NotNull
        @Positive
        Long productionCycleId,

        @Size(max = 200)
        String batchName,

        @NotEmpty
        @Size(max = 100)
        List<@NotNull @Positive Long> harvestEventIds

) {}
