package com.smat.backend.traceability.dto;

import jakarta.validation.constraints.*;

public record PublishRequest(

        @NotNull
        @PositiveOrZero
        Long version,
        Boolean includeApprovedPhotos

) {}