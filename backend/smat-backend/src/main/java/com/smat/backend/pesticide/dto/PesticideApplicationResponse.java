
package com.smat.backend.pesticide.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record PesticideApplicationResponse(

        Long id,

        Long farmingLogId,

        UUID clientApplicationId,

        String productName,

        String activeIngredient,

        BigDecimal appliedDose,

        String doseUnit,

        Integer phiDays,

        String sourceReference,

        String notes

) {}
