package com.smat.backend.traceability.dto;

import jakarta.validation.constraints.*;

public record RevokeRequest(

        @NotNull
        @PositiveOrZero
        Long version,

        @NotBlank
        @Size(max = 2000)
        String reason

) {}