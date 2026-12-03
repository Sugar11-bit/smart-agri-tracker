
package com.smat.backend.harvest.repository;

import com.smat.backend.harvest.dto.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class HarvestEventRepository {

    private final JdbcTemplate jdbc;

    public HarvestEventRepository(
            JdbcTemplate jdbc
    ) {
        this.jdbc = jdbc;
    }

    private final RowMapper<HarvestEventResponse> mapper =
            (rs, rowNum) -> new HarvestEventResponse(

                    rs.getLong("id"),

                    rs.getObject(
                            "client_harvest_id",
                            UUID.class
                    ),

                    rs.getLong("production_cycle_id"),

                    rs.getLong("farmer_user_id"),

                    rs.getObject(
                            "harvest_date",
                            LocalDate.class
                    ),

                    rs.getBigDecimal("quantity_kg"),

                    rs.getString("product_form"),

                    rs.getString("notes"),

                    rs.getObject(
                            "created_at",
                            OffsetDateTime.class
                    )
            );

    public Optional<HarvestEventResponse>
    insert(
            Long farmerUserId,
            CreateHarvestEventRequest request
    ) {

        String sql = """
            INSERT INTO harvest_events (
                client_harvest_id,
                production_cycle_id,
                farmer_user_id,
                harvest_date,
                quantity_kg,
                product_form,
                notes
            )
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (client_harvest_id)
                DO NOTHING
            RETURNING *
            """;

        return jdbc.query(
                sql,
                mapper,
                request.clientHarvestId(),
                request.productionCycleId(),
                farmerUserId,
                request.harvestDate(),
                request.quantityKg(),
                request.productForm(),
                request.notes()
        ).stream().findFirst();
    }

    public Optional<HarvestEventResponse>
    findByClientId(UUID clientId) {

        return jdbc.query(
                """
                SELECT *
                FROM harvest_events
                WHERE client_harvest_id = ?
                """,
                mapper,
                clientId
        ).stream().findFirst();
    }

    public List<HarvestEventResponse> findByCycle(
            Long cycleId,
            Long farmerUserId
    ) {

        return jdbc.query(
                """
                SELECT *
                FROM harvest_events
                WHERE production_cycle_id = ?
                  AND farmer_user_id = ?
                ORDER BY harvest_date DESC, id DESC
                """,
                mapper,
                cycleId,
                farmerUserId
        );
    }
}
