
package com.smat.backend.pesticide.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.UUID;

public record PesticideApplicationRequest(

        @NotNull
        UUID clientApplicationId,

        @NotBlank
        @Size(max = 200)
        String productName,

        @Size(max = 300)
        String activeIngredient,

        @Positive
        @Digits(integer = 10, fraction = 4)
        BigDecimal appliedDose,

        @Size(max = 30)
        String doseUnit,

        @PositiveOrZero
        Integer phiDays,

        @Size(max = 500)
        String sourceReference,

        @Size(max = 2000)
        String notes

) {}
