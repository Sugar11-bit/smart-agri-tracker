
package com.smat.backend.qc.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record QcFarmingLogItemResponse(

        Long id,

        Long organizationId,

        Long plotId,

        Long farmerUserId,

        Long plantingId,

        Long productionCycleId,

        String activityType,

        LocalDate activityDate,

        String notes,

        OffsetDateTime clientCreatedAt,

        Long photoCount,

        Boolean hasLocation

) {}
