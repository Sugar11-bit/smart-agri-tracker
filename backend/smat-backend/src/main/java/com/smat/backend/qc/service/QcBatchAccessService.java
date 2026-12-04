
package com.smat.backend.qc.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class QcBatchAccessService {

    private final JdbcTemplate jdbc;
    private final QcAccessService qcAccess;

    public QcBatchAccessService(
            JdbcTemplate jdbc,
            QcAccessService qcAccess
    ) {
        this.jdbc = jdbc;
        this.qcAccess = qcAccess;
    }

    public record BatchScope(
            Long batchId,
            Long organizationId,
            Long plotId,
            Long plantingId,
            Long productionCycleId,
            Long membershipId
    ) {}

    private static final String SCOPE_SQL = """
        SELECT DISTINCT
            b.id AS batch_id,
            p.organization_id,
            p.id AS plot_id,
            pl.id AS planting_id,
            c.id AS cycle_id,
            m.id AS membership_id

        FROM harvest_batches b

        JOIN production_cycles c
            ON c.id = b.production_cycle_id

        JOIN plantings pl
            ON pl.id = c.planting_id
           AND pl.organization_id =
               c.organization_id

        JOIN plots p
            ON p.id = pl.plot_id
           AND p.organization_id =
               pl.organization_id

        JOIN organizations o
            ON o.id = p.organization_id

        JOIN plot_assignments pa
            ON pa.plot_id = p.id
           AND pa.organization_id =
               p.organization_id

        JOIN organization_memberships m
            ON m.id = pa.membership_id
           AND m.organization_id =
               pa.organization_id

        JOIN users u
            ON u.id = m.user_id

        WHERE u.id = ?
          AND u.is_active = TRUE
          AND m.is_active = TRUE
          AND m.role = 'QC'
          AND pa.ended_at IS NULL
          AND pa.assigned_at <= CURRENT_TIMESTAMP
          AND b.status IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'NEEDS_REVISION', 'PUBLISHED')
          AND p.status = 'ACTIVE'
          AND o.status = 'ACTIVE'
        """;

    public BatchScope requireAccess(
            Jwt jwt,
            Long batchId
    ) {

        Long userId = qcAccess.getUserId(jwt);

        var rows = jdbc.query(
                SCOPE_SQL + " AND b.id = ?",
                (rs, n) -> new BatchScope(
                        rs.getLong("batch_id"),
                        rs.getLong("organization_id"),
                        rs.getLong("plot_id"),
                        rs.getLong("planting_id"),
                        rs.getLong("cycle_id"),
                        rs.getLong("membership_id")
                ),
                userId,
                batchId
        );

        if (rows.size() != 1) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "QC is not assigned to this batch"
            );
        }

        return rows.get(0);
    }

    public List<Long> findAssignedBatchIds(
            Jwt jwt, Long organizationId, Long plotId
    ) {

        Long userId = qcAccess.getUserId(jwt);
        if (organizationId != null && plotId != null) {
            qcAccess.requireAssignedPlot(jwt, organizationId, plotId);
        } else {
            Boolean isQc = jdbc.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM organization_memberships m
                        JOIN users u ON u.id = m.user_id
                        JOIN organizations o ON o.id = m.organization_id
                        WHERE u.id = ? AND u.is_active = TRUE
                          AND m.is_active = TRUE AND m.role = 'QC'
                          AND o.status = 'ACTIVE'
                    )
                    """, Boolean.class, userId);
            if (!Boolean.TRUE.equals(isQc)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Active QC membership required");
            }
        }

        return jdbc.query(
                SCOPE_SQL + """
                    AND (CAST(? AS BIGINT) IS NULL OR p.organization_id = ?)
                    AND (CAST(? AS BIGINT) IS NULL OR p.id = ?)
                    ORDER BY batch_id DESC
                    """,

                (rs, n) -> rs.getLong("batch_id"),

                userId, organizationId, organizationId, plotId, plotId
        ).stream().distinct().toList();
    }
}
