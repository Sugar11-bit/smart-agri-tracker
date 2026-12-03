
package com.smat.backend.harvest.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CreateHarvestEventRequest(

        @NotNull
        UUID clientHarvestId,

        @NotNull
        @Positive
        Long productionCycleId,

        @NotNull
        @PastOrPresent
        LocalDate harvestDate,

        @NotNull
        @Positive
        @Digits(integer = 11, fraction = 3)
        BigDecimal quantityKg,

        @NotBlank
        @Pattern(regexp = "FRESH|DRIED|OTHER")
        String productForm,

        @Size(max = 2000)
        String notes

) {}
