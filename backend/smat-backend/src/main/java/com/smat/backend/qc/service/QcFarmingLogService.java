
package com.smat.backend.qc.service;

import com.smat.backend.qc.dto.QcFarmingLogItemResponse;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Service
public class QcFarmingLogService {

    private final JdbcTemplate jdbc;
    private final QcAccessService access;

    public QcFarmingLogService(
            JdbcTemplate jdbc,
            QcAccessService access
    ) {
        this.jdbc = jdbc;
        this.access = access;
    }

    @Transactional(readOnly = true)
    public List<QcFarmingLogItemResponse> getLogs(
            Jwt jwt,
            Long organizationId,
            Long plotId
    ) {

        access.requireAssignedPlot(
                jwt,
                organizationId,
                plotId
        );

        Long userId = access.getUserId(jwt);

        String sql = """
            SELECT
                l.id,
                l.organization_id,
                l.plot_id,
                l.farmer_user_id,
                l.planting_id,
                l.production_cycle_id,
                l.activity_type,
                l.activity_date,
                l.notes,
                l.client_created_at,

                (
                    SELECT COUNT(*)
                    FROM farming_log_photos ph
                    WHERE ph.farming_log_id = l.id
                ) AS photo_count,

                EXISTS (
                    SELECT 1
                    FROM farming_log_locations loc
                    WHERE loc.farming_log_id = l.id
                ) AS has_location

            FROM farming_logs l

            WHERE l.organization_id = ?
              AND l.plot_id = ?

              AND EXISTS (
                  SELECT 1
                  FROM plot_assignments pa

                  JOIN organization_memberships m
                      ON m.id = pa.membership_id
                     AND m.organization_id =
                         pa.organization_id

                  JOIN users u
                      ON u.id = m.user_id

                  JOIN plots p
                      ON p.id = pa.plot_id
                     AND p.organization_id =
                         pa.organization_id

                  JOIN organizations o
                      ON o.id = m.organization_id

                  WHERE pa.plot_id = l.plot_id
                    AND pa.organization_id =
                        l.organization_id
                    AND m.user_id = ?
                    AND m.role = 'QC'
                    AND m.is_active = TRUE
                    AND u.is_active = TRUE
                    AND pa.ended_at IS NULL
                    AND p.status = 'ACTIVE'
                    AND o.status = 'ACTIVE'
              )

            ORDER BY l.activity_date DESC,
                     l.id DESC
            """;

        return jdbc.query(
                sql,

                (rs, rowNum) ->
                        new QcFarmingLogItemResponse(

                                rs.getLong("id"),

                                rs.getLong("organization_id"),

                                rs.getLong("plot_id"),

                                rs.getLong("farmer_user_id"),

                                rs.getObject(
                                        "planting_id",
                                        Long.class
                                ),

                                rs.getObject(
                                        "production_cycle_id",
                                        Long.class
                                ),

                                rs.getString("activity_type"),

                                rs.getObject(
                                        "activity_date",
                                        LocalDate.class
                                ),

                                rs.getString("notes"),

                                rs.getObject(
                                        "client_created_at",
                                        OffsetDateTime.class
                                ),

                                rs.getLong("photo_count"),

                                rs.getBoolean("has_location")
                        ),

                organizationId,
                plotId,
                userId
        );
    }
}
