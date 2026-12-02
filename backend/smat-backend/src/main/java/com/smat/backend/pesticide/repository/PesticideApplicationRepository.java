
package com.smat.backend.pesticide.repository;

import com.smat.backend.pesticide.dto
        .PesticideApplicationRequest;

import com.smat.backend.pesticide.dto
        .PesticideApplicationResponse;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class PesticideApplicationRepository {

    private final JdbcTemplate jdbc;

    public PesticideApplicationRepository(
            JdbcTemplate jdbc
    ) {
        this.jdbc = jdbc;
    }

    public void insert(
            Long logId,
            PesticideApplicationRequest request
    ) {

        String sql = """
            INSERT INTO pesticide_applications (
                farming_log_id,
                client_application_id,
                product_name,
                active_ingredient,
                applied_dose,
                dose_unit,
                phi_days,
                source_reference,
                notes
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

        jdbc.update(
                sql,
                logId,
                request.clientApplicationId(),
                request.productName(),
                request.activeIngredient(),
                request.appliedDose(),
                request.doseUnit(),
                request.phiDays(),
                request.sourceReference(),
                request.notes()
        );
    }

    public List<PesticideApplicationResponse>
    findByFarmingLogId(Long logId) {

        String sql = """
            SELECT *
            FROM pesticide_applications
            WHERE farming_log_id = ?
            ORDER BY id ASC
            """;

        return jdbc.query(
                sql,

                (rs, rowNum) ->
                        new PesticideApplicationResponse(

                                rs.getLong("id"),

                                rs.getLong("farming_log_id"),

                                rs.getObject(
                                        "client_application_id",
                                        UUID.class
                                ),

                                rs.getString("product_name"),

                                rs.getString("active_ingredient"),

                                rs.getBigDecimal("applied_dose"),

                                rs.getString("dose_unit"),

                                rs.getObject(
                                        "phi_days",
                                        Integer.class
                                ),

                                rs.getString("source_reference"),

                                rs.getString("notes")
                        ),

                logId
        );
    }
}
