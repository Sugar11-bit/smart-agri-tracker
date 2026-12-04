
package com.smat.backend.harvest.repository;

import com.smat.backend.harvest.dto.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

@Repository
public class HarvestBatchRepository {

    private final JdbcTemplate jdbc;

    public HarvestBatchRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record BatchRow(
            Long id,
            UUID clientBatchId,
            Long productionCycleId,
            Long farmerUserId,
            String batchCode,
            String batchName,
            String productForm,
            String status,
            Long version,
            OffsetDateTime createdAt,
            OffsetDateTime submittedAt
    ) {}

    private final RowMapper<BatchRow> batchMapper =
            (rs, n) -> new BatchRow(
                    rs.getLong("id"),
                    rs.getObject(
                            "client_batch_id", UUID.class
                    ),
                    rs.getLong("production_cycle_id"),
                    rs.getLong("farmer_user_id"),
                    rs.getString("batch_code"),
                    rs.getString("batch_name"),
                    rs.getString("product_form"),
                    rs.getString("status"),
                    rs.getLong("version"),
                    rs.getObject(
                            "created_at", OffsetDateTime.class
                    ),
                    rs.getObject(
                            "submitted_at", OffsetDateTime.class
                    )
            );

    private final RowMapper<HarvestEventResponse> eventMapper =
            (rs, n) -> new HarvestEventResponse(
                    rs.getLong("id"),
                    rs.getObject(
                            "client_harvest_id", UUID.class
                    ),
                    rs.getLong("production_cycle_id"),
                    rs.getLong("farmer_user_id"),
                    rs.getObject(
                            "harvest_date", LocalDate.class
                    ),
                    rs.getBigDecimal("quantity_kg"),
                    rs.getString("product_form"),
                    rs.getString("notes"),
                    rs.getObject(
                            "created_at", OffsetDateTime.class
                    )
            );

    public List<HarvestEventResponse> findAvailableEvents(
            Long cycleId,
            Long farmerId
    ) {

        return jdbc.query("""
            SELECT e.*
            FROM harvest_events e
            WHERE e.production_cycle_id = ?
              AND e.farmer_user_id = ?
              AND NOT EXISTS (
                  SELECT 1
                  FROM harvest_batch_items bi
                  WHERE bi.harvest_event_id = e.id
              )
            ORDER BY e.harvest_date DESC, e.id DESC
            """,
                eventMapper,
                cycleId,
                farmerId
        );
    }

    public Optional<HarvestEventResponse> findEvent(
            Long eventId
    ) {

        return jdbc.query("""
            SELECT *
            FROM harvest_events
            WHERE id = ?
            """,
                eventMapper,
                eventId
        ).stream().findFirst();
    }

    public Optional<Long> findAllocatedBatchId(
            Long eventId
    ) {

        return jdbc.query("""
            SELECT harvest_batch_id
            FROM harvest_batch_items
            WHERE harvest_event_id = ?
            """,
                (rs, n) -> rs.getLong(1),
                eventId
        ).stream().findFirst();
    }

    public Optional<BatchRow> insertBatch(
            UUID clientBatchId,
            Long cycleId,
            Long farmerId,
            String code,
            String name,
            String productForm
    ) {

        return jdbc.query("""
            INSERT INTO harvest_batches (
                client_batch_id,
                production_cycle_id,
                farmer_user_id,
                batch_code,
                batch_name,
                product_form
            )
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (client_batch_id) DO NOTHING
            RETURNING *
            """,
                batchMapper,
                clientBatchId,
                cycleId,
                farmerId,
                code,
                name,
                productForm
        ).stream().findFirst();
    }

    public Optional<BatchRow> findByClientId(
            UUID clientId
    ) {

        return jdbc.query("""
            SELECT *
            FROM harvest_batches
            WHERE client_batch_id = ?
            """,
                batchMapper,
                clientId
        ).stream().findFirst();
    }

    public Optional<BatchRow> findById(
            Long batchId
    ) {

        return jdbc.query("""
            SELECT *
            FROM harvest_batches
            WHERE id = ?
            """,
                batchMapper,
                batchId
        ).stream().findFirst();
    }

    public Optional<BatchRow> lockById(
            Long batchId
    ) {

        return jdbc.query("""
            SELECT *
            FROM harvest_batches
            WHERE id = ?
            FOR UPDATE
            """,
                batchMapper,
                batchId
        ).stream().findFirst();
    }

    public List<BatchRow> findByCycle(
            Long cycleId,
            Long farmerId
    ) {

        return jdbc.query("""
            SELECT *
            FROM harvest_batches
            WHERE production_cycle_id = ?
              AND farmer_user_id = ?
            ORDER BY id DESC
            """,
                batchMapper,
                cycleId,
                farmerId
        );
    }

    public void insertItem(
            Long batchId,
            Long eventId
    ) {

        jdbc.update("""
            INSERT INTO harvest_batch_items (
                harvest_batch_id,
                harvest_event_id
            )
            VALUES (?, ?)
            """,
                batchId,
                eventId
        );
    }

    public void deleteItems(Long batchId) {

        jdbc.update("""
            DELETE FROM harvest_batch_items
            WHERE harvest_batch_id = ?
            """,
                batchId
        );
    }

    public List<HarvestEventResponse> findBatchEvents(
            Long batchId
    ) {

        return jdbc.query("""
            SELECT e.*
            FROM harvest_batch_items bi
            JOIN harvest_events e
                ON e.id = bi.harvest_event_id
            WHERE bi.harvest_batch_id = ?
            ORDER BY e.harvest_date, e.id
            """,
                eventMapper,
                batchId
        );
    }

    public int updateDraft(
            Long batchId,
            String name,
            String productForm,
            Long version
    ) {

        return jdbc.update("""
            UPDATE harvest_batches
            SET batch_name = ?,
                product_form = ?,
                version = version + 1
            WHERE id = ?
              AND status IN ('DRAFT', 'NEEDS_REVISION')
              AND version = ?
            """,
                name,
                productForm,
                batchId,
                version
        );
    }

    public int submit(
            Long batchId,
            Long version
    ) {

        return jdbc.update("""
            UPDATE harvest_batches
            SET status = 'SUBMITTED',
                submitted_at = NOW(),
                version = version + 1
            WHERE id = ?
              AND status IN ('DRAFT', 'NEEDS_REVISION')
              AND version = ?
            """,
                batchId,
                version
        );
    }

    public HarvestBatchResponse toResponse(
            BatchRow row
    ) {

        var events = findBatchEvents(row.id());

        BigDecimal total = BigDecimal.ZERO;

        for (var event : events) {
            total = total.add(event.quantityKg());
        }

        return new HarvestBatchResponse(
                row.id(),
                row.clientBatchId(),
                row.productionCycleId(),
                row.farmerUserId(),
                row.batchCode(),
                row.batchName(),
                row.productForm(),
                row.status(),
                row.version(),
                total,
                row.createdAt(),
                row.submittedAt(),
                events
        );
    }
}
