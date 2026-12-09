
package com.smat.backend.traceability.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public class TraceabilityRepository {

    private final JdbcTemplate jdbc;

    public TraceabilityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record PublicationRow(

            Long id,
            Long batchId,
            Long inspectionId,
            Integer version,
            String status,
            String snapshot,
            OffsetDateTime publishedAt
    ) {}

    private final RowMapper<PublicationRow> mapper =
            (rs, n) -> new PublicationRow(

                    rs.getLong("id"),

                    rs.getLong("harvest_batch_id"),

                    rs.getLong("qc_inspection_id"),

                    rs.getInt("publication_version"),

                    rs.getString("status"),

                    rs.getString("public_snapshot"),

                    rs.getObject(
                            "published_at",
                            OffsetDateTime.class
                    )
            );

    public Optional<PublicationRow> findLatest(
            Long batchId
    ) {

        return jdbc.query("""
            SELECT *
            FROM traceability_publications
            WHERE harvest_batch_id = ?
            ORDER BY publication_version DESC
            LIMIT 1
            """,
                mapper,
                batchId
        ).stream().findFirst();
    }

    public Optional<PublicationRow> findActive(
            Long batchId
    ) {

        return jdbc.query("""
            SELECT *
            FROM traceability_publications
            WHERE harvest_batch_id = ?
              AND status = 'PUBLISHED'
            """,
                mapper,
                batchId
        ).stream().findFirst();
    }

    public int nextVersion(Long batchId) {

        return jdbc.queryForObject("""
            SELECT COALESCE(
                MAX(publication_version), 0
            ) + 1

            FROM traceability_publications

            WHERE harvest_batch_id = ?
            """,
                Integer.class,
                batchId
        );
    }

    public void supersedeActive(Long batchId) {

        jdbc.update("""
            UPDATE traceability_publications

            SET status = 'SUPERSEDED'

            WHERE harvest_batch_id = ?
              AND status = 'PUBLISHED'
            """,
                batchId
        );
    }

    public PublicationRow insert(
            Long batchId,
            Long inspectionId,
            Integer version,
            Long membershipId,
            String snapshot
    ) {

        return jdbc.query("""
            INSERT INTO traceability_publications (

                harvest_batch_id,
                qc_inspection_id,
                publication_version,
                published_by_membership_id,
                public_snapshot
            )

            VALUES (
                ?, ?, ?, ?, CAST(? AS JSONB)
            )

            RETURNING *
            """,

                mapper,
                batchId,
                inspectionId,
                version,
                membershipId,
                snapshot

        ).stream().findFirst().orElseThrow();
    }

    public Optional<UUID> findToken(
            Long batchId
    ) {

        return jdbc.query("""
            SELECT public_token
            FROM qr_codes
            WHERE harvest_batch_id = ?
            """,

                (rs, n) -> rs.getObject(
                        "public_token",
                        UUID.class
                ),

                batchId

        ).stream().findFirst();
    }

    public UUID getOrCreateToken(
            Long batchId
    ) {

        var existing = findToken(batchId);

        if (existing.isPresent()) {
            return existing.get();
        }

        for (int attempt = 0;
             attempt < 5;
             attempt++) {

            UUID token = UUID.randomUUID();

            var inserted = jdbc.query("""
                INSERT INTO qr_codes (
                    harvest_batch_id,
                    public_token
                )

                VALUES (?, ?)

                ON CONFLICT DO NOTHING

                RETURNING public_token
                """,

                    (rs, n) -> rs.getObject(
                            "public_token",
                            UUID.class
                    ),

                    batchId,
                    token

            ).stream().findFirst();

            if (inserted.isPresent()) {
                return inserted.get();
            }

            existing = findToken(batchId);

            if (existing.isPresent()) {
                return existing.get();
            }
        }

        throw new IllegalStateException(
                "Cannot generate QR token"
        );
    }

    public Optional<Long> findBatchIdByToken(
            UUID token
    ) {

        return jdbc.query("""
            SELECT harvest_batch_id
            FROM qr_codes
            WHERE public_token = ?
            """,

                (rs, n) -> rs.getLong(1),
                token

        ).stream().findFirst();
    }

    public int markBatchPublished(
            Long batchId,
            Long version
    ) {

        return jdbc.update("""
            UPDATE harvest_batches

            SET status = 'PUBLISHED',
                version = version + 1

            WHERE id = ?
              AND version = ?
              AND status = 'APPROVED'
            """,

                batchId,
                version
        );
    }

    public int revoke(
            Long publicationId,
            String reason
    ) {

        return jdbc.update("""
            UPDATE traceability_publications

            SET status = 'REVOKED',

                revoked_at = NOW(),

                revoke_reason = ?

            WHERE id = ?
              AND status = 'PUBLISHED'
            """,

                reason,
                publicationId
        );
    }

    public int reopenBatch(
            Long batchId,
            Long version
    ) {

        return jdbc.update("""
            UPDATE harvest_batches

            SET status = 'NEEDS_REVISION',

                version = version + 1

            WHERE id = ?
              AND version = ?
              AND status IN (
                  'APPROVED',
                  'PUBLISHED'
              )
            """,

                batchId,
                version
        );
    }
}
