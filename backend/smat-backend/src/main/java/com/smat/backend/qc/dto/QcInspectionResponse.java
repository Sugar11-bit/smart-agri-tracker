
package com.smat.backend.qc.dto;

import java.time.OffsetDateTime;

public record QcInspectionResponse(

        Long id,

        Long harvestBatchId,

        Long qcMembershipId,

        Long batchVersion,

        String decision,

        String phiStatus,

        Boolean historyConfirmed,

        String notes,

        OffsetDateTime inspectedAt

) {}
