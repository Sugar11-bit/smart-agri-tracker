package com.smat.backend.harvest.dto;

import jakarta.validation.constraints.*;

public record BatchVersionRequest(

        @NotNull
        @PositiveOrZero
        Long version

) {}