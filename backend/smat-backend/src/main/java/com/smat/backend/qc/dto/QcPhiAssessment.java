package com.smat.backend.qc.dto;

import com.smat.backend.pesticide.dto.PesticideApplicationResponse;

import java.time.LocalDate;
import java.util.List;

public record QcPhiAssessment(Status status, LocalDate earliestHarvestDate) {

    public enum Status { NOT_APPLICABLE, UNKNOWN, FAIL, PASS }

    public static QcPhiAssessment evaluate(
            String activityType,
            LocalDate activityDate,
            List<PesticideApplicationResponse> applications,
            LocalDate harvestDate,
            boolean referencesVerified
    ) {
        if (!"SPRAYING".equals(activityType)) {
            return new QcPhiAssessment(Status.NOT_APPLICABLE, null);
        }

        LocalDate latestKnownDate = null;
        boolean missingDeclaration = applications.isEmpty();
        for (var application : applications) {
            if (application.phiDays() == null
                    || application.sourceReference() == null
                    || application.sourceReference().isBlank()) {
                missingDeclaration = true;
                continue;
            }

            LocalDate earliestDate = activityDate.plusDays(application.phiDays());
            if (latestKnownDate == null || earliestDate.isAfter(latestKnownDate)) {
                latestKnownDate = earliestDate;
            }
        }

        LocalDate earliestHarvestDate = missingDeclaration ? null : latestKnownDate;
        if (harvestDate == null || !referencesVerified) {
            return new QcPhiAssessment(Status.UNKNOWN, earliestHarvestDate);
        }
        if (latestKnownDate != null && harvestDate.isBefore(latestKnownDate)) {
            return new QcPhiAssessment(Status.FAIL, earliestHarvestDate);
        }
        return new QcPhiAssessment(
                missingDeclaration ? Status.UNKNOWN : Status.PASS, earliestHarvestDate
        );
    }
}
