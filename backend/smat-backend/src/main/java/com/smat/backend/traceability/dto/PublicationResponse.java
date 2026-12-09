package com.smat.backend.traceability.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PublicationResponse(

        Long batchId,

        Long publicationId,

        Integer publicationVersion,

        String status,

        Long batchVersion,

        UUID publicToken,

        String traceUrl,

        OffsetDateTime publishedAt

) {}