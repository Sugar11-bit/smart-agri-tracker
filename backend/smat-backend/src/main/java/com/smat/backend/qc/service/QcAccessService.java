
package com.smat.backend.qc.service;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class QcAccessService {

    private final JdbcTemplate jdbc;

    public QcAccessService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Long getUserId(Jwt jwt) {

        if (jwt == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required"
            );
        }

        try {
            return Long.parseLong(jwt.getSubject());
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid authentication"
            );
        }
    }

    public void requireAssignedPlot(
            Jwt jwt,
            Long organizationId,
            Long plotId
    ) {
        Long userId = getUserId(jwt);

        String sql = """
            SELECT EXISTS (
                SELECT 1
                FROM users u

                JOIN organization_memberships m
                    ON m.user_id = u.id

                JOIN plot_assignments pa
                    ON pa.membership_id = m.id
                   AND pa.organization_id =
                       m.organization_id

                JOIN plots p
                    ON p.id = pa.plot_id
                   AND p.organization_id =
                       pa.organization_id

                JOIN organizations o
                    ON o.id = p.organization_id

                WHERE u.id = ?
                  AND m.organization_id = ?
                  AND p.id = ?
                  AND u.is_active = TRUE
                  AND m.is_active = TRUE
                  AND m.role = 'QC'
                  AND pa.ended_at IS NULL
                  AND pa.assigned_at <= CURRENT_TIMESTAMP
                  AND p.status = 'ACTIVE'
                  AND o.status = 'ACTIVE'
            )
            """;

        Boolean allowed = jdbc.queryForObject(
                sql,
                Boolean.class,
                userId,
                organizationId,
                plotId
        );

        if (!Boolean.TRUE.equals(allowed)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "QC is not assigned to this plot"
            );
        }
    }

    public void requireReadableLog(
            Jwt jwt,
            Long logId
    ) {
        Long userId = getUserId(jwt);

        String sql = """
            SELECT EXISTS (
                SELECT 1
                FROM farming_logs l

                JOIN plots p
                    ON p.id = l.plot_id
                   AND p.organization_id =
                       l.organization_id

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

                JOIN organizations o
                    ON o.id = m.organization_id

                WHERE l.id = ?
                  AND u.id = ?
                  AND u.is_active = TRUE
                  AND m.is_active = TRUE
                  AND m.role = 'QC'
                  AND pa.ended_at IS NULL
                  AND pa.assigned_at <= CURRENT_TIMESTAMP
                  AND p.status = 'ACTIVE'
                  AND o.status = 'ACTIVE'
            )
            """;

        Boolean allowed = jdbc.queryForObject(
                sql,
                Boolean.class,
                logId,
                userId
        );

        if (!Boolean.TRUE.equals(allowed)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "QC cannot access this farming log"
            );
        }
    }
}
