
package com.smat.backend.qc.service;

import com.smat.backend.harvest.dto.HarvestBatchResponse;

import com.smat.backend.pesticide.service
        .HarvestEligibilityService;

import com.smat.backend.pesticide.service
        .HarvestEligibilityService.Status;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

@Service
public class QcPhiEvaluationService {

    private final JdbcTemplate jdbc;

    private final HarvestEligibilityService eligibility;

    public QcPhiEvaluationService(
            JdbcTemplate jdbc,
            HarvestEligibilityService eligibility
    ) {
        this.jdbc = jdbc;
        this.eligibility = eligibility;
    }

    public record ApplicationRow(
            Long logId,
            Long applicationId,
            Long plantingId,
            String productName,
            LocalDate applicationDate,
            Integer phiDays,
            String sourceReference
    ) {}

    public record PhiCheck(
            Long harvestEventId,
            LocalDate harvestDate,
            Long farmingLogId,
            Long applicationId,
            String productName,
            LocalDate applicationDate,
            Integer phiDays,
            LocalDate boundaryDate,
            Status status
    ) {}

    public record Evaluation(
            Status status,
            List<PhiCheck> checks
    ) {}

    public List<ApplicationRow> loadApplications(
            QcBatchAccessService.BatchScope scope,
            LocalDate latestHarvestDate
    ) {

        return jdbc.query("""
            SELECT
                l.id AS log_id,
                l.planting_id,
                l.activity_date,

                pa.id AS application_id,
                pa.product_name,
                pa.phi_days,
                pa.source_reference

            FROM farming_logs l

            LEFT JOIN pesticide_applications pa
                ON pa.farming_log_id = l.id

            WHERE l.organization_id = ?
              AND l.plot_id = ?

              AND (
                  l.planting_id = ?
                  OR l.planting_id IS NULL
              )

              AND l.activity_date <= ?

              AND (
                  l.activity_type = 'SPRAYING'
                  OR pa.id IS NOT NULL
              )

            ORDER BY l.activity_date, l.id, pa.id
            """,

                (rs, n) -> new ApplicationRow(

                        rs.getLong("log_id"),

                        rs.getObject(
                                "application_id", Long.class
                        ),

                        rs.getObject(
                                "planting_id", Long.class
                        ),

                        rs.getString("product_name"),

                        rs.getObject(
                                "activity_date", LocalDate.class
                        ),

                        rs.getObject(
                                "phi_days", Integer.class
                        ),

                        rs.getString("source_reference")
                ),

                scope.organizationId(),
                scope.plotId(),
                scope.plantingId(),
                latestHarvestDate
        );
    }

    public Evaluation evaluate(
            HarvestBatchResponse batch,
            List<ApplicationRow> applications,
            Set<Long> verifiedIds,
            boolean historyConfirmed
    ) {

        boolean hasUnknown =
                !historyConfirmed
                        || batch.events().isEmpty();

        boolean hasFailure = false;

        List<PhiCheck> checks =
                new ArrayList<>();

        for (var event : batch.events()) {

            for (var application : applications) {

                if (application.applicationDate()
                        .isAfter(event.harvestDate())) {

                    continue;
                }

                boolean verified =
                        application.applicationId() != null

                                && verifiedIds.contains(
                                application.applicationId()
                        )

                                && application.sourceReference()
                                != null

                                && !application.sourceReference()
                                .isBlank()

                                && application.plantingId()
                                != null;

                var result = eligibility.check(

                        application.applicationDate(),

                        application.phiDays(),

                        event.harvestDate(),

                        verified
                );

                if (result.status() == Status.FAIL) {

                    hasFailure = true;

                } else if (
                        result.status() == Status.UNKNOWN
                ) {

                    hasUnknown = true;
                }

                checks.add(new PhiCheck(

                        event.id(),
                        event.harvestDate(),

                        application.logId(),
                        application.applicationId(),

                        application.productName(),

                        application.applicationDate(),
                        application.phiDays(),

                        result.boundaryDate(),
                        result.status()
                ));
            }
        }

        Status status = hasFailure
                ? Status.FAIL

                : hasUnknown
                ? Status.UNKNOWN
                : Status.PASS;

        return new Evaluation(
                status,
                List.copyOf(checks)
        );
    }
}
