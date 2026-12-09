
package com.smat.backend.qc.repository;

import com.smat.backend.qc.dto.QcInspectionResponse;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class QcInspectionRepository {
    public record ApprovedEvidence(
            Long inspectionId,
            Long batchVersion,
            String snapshot
    ) {}

    public Optional<ApprovedEvidence> findLatestApproval(
            Long batchId
    ) {

        return jdbc.query("""
        SELECT
            id,
            batch_version,
            evidence_snapshot::text AS snapshot

        FROM qc_inspections

        WHERE harvest_batch_id = ?
          AND decision = 'APPROVED'
          AND phi_status = 'PASS'
          AND history_confirmed = TRUE

        ORDER BY id DESC
        LIMIT 1
        """,

                (rs, n) -> new ApprovedEvidence(

                        rs.getLong("id"),

                        rs.getLong("batch_version"),

                        rs.getString("snapshot")
                ),

                batchId

        ).stream().findFirst();
    }


    private final JdbcTemplate jdbc;

    public QcInspectionRepository(
            JdbcTemplate jdbc
    ) {
        this.jdbc = jdbc;
    }

    private final RowMapper<QcInspectionResponse>
            mapper = (rs, n) ->

            new QcInspectionResponse(

                    rs.getLong("id"),
                    rs.getLong("harvest_batch_id"),
                    rs.getLong("qc_membership_id"),
                    rs.getLong("batch_version"),

                    rs.getString("decision"),
                    rs.getString("phi_status"),

                    rs.getBoolean("history_confirmed"),

                    rs.getString("notes"),

                    rs.getObject(
                            "inspected_at", OffsetDateTime.class
                    )
            );

    public QcInspectionResponse insert(
            Long batchId,
            Long membershipId,
            Long version,
            String decision,
            String phiStatus,
            boolean historyConfirmed,
            String notes,
            String snapshot
    ) {

        return jdbc.query("""
            INSERT INTO qc_inspections (

                harvest_batch_id,
                qc_membership_id,
                batch_version,

                decision,
                phi_status,
                history_confirmed,

                notes,
                evidence_snapshot
            )
            VALUES (
                ?, ?, ?, ?, ?, ?, ?, CAST(? AS JSONB)
            )
            RETURNING *
            """,

                mapper,

                batchId,
                membershipId,
                version,

                decision,
                phiStatus,
                historyConfirmed,

                notes,
                snapshot

        ).stream().findFirst().orElseThrow();
    }

    public List<QcInspectionResponse> findHistory(
            Long batchId
    ) {

        return jdbc.query("""
            SELECT *
            FROM qc_inspections
            WHERE harvest_batch_id = ?
            ORDER BY inspected_at DESC, id DESC
            """,
                mapper,
                batchId
        );
    }

    public int updateBatchStatus(
            Long batchId,
            Long version,
            String status
    ) {

        return jdbc.update("""
            UPDATE harvest_batches

            SET status = ?,
                version = version + 1

            WHERE id = ?
              AND version = ?
              AND status = 'SUBMITTED'
            """,

                status,
                batchId,
                version
        );
    }
}
