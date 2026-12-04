
package com.smat.backend.qc.dto;

import jakarta.validation.constraints.*;

import java.util.Set;

public record QcInspectionRequest(

        @NotNull
        @PositiveOrZero
        Long version,

        @NotBlank
        @Pattern(
                regexp = "APPROVED|REJECTED|NEEDS_REVISION"
        )
        String decision,

        @NotBlank
        @Size(max = 2000)
        String notes,

        @NotNull
        Boolean historyConfirmed,

        @NotNull
        @Size(max = 10000)
        Set<@NotNull @Positive Long>
        verifiedApplicationIds,

        @NotBlank
        @Size(max = 128)
        String evidenceToken

) {}
