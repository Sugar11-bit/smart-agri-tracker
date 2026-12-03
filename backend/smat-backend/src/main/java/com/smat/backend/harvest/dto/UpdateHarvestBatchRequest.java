
package com.smat.backend.harvest.dto;

import jakarta.validation.constraints.*;

import java.util.List;

public record UpdateHarvestBatchRequest(

        @NotNull
        @PositiveOrZero
        Long version,

        @NotBlank
        @Size(max = 200)
        String batchName,

        @NotEmpty
        @Size(max = 100)
        List<@NotNull @Positive Long> harvestEventIds

) {}
