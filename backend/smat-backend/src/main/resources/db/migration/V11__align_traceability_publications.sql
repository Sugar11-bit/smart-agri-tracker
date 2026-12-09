-- Align the already-applied V10 schema with the current publication repository.
-- Keep existing publications and their snapshot hashes.
ALTER TABLE traceability_publications
    RENAME COLUMN version TO publication_version;

ALTER TABLE traceability_publications
    ADD COLUMN published_by_membership_id BIGINT;

-- Historical rows inherit the QC membership of their inspection.
UPDATE traceability_publications AS publication
SET published_by_membership_id = inspection.qc_membership_id
FROM qc_inspections AS inspection
WHERE inspection.id = publication.qc_inspection_id;

ALTER TABLE traceability_publications
    ALTER COLUMN published_by_membership_id SET NOT NULL,
    ADD CONSTRAINT fk_publication_membership
        FOREIGN KEY (published_by_membership_id)
        REFERENCES organization_memberships(id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT uq_publication_inspection
        UNIQUE (qc_inspection_id);

ALTER TABLE traceability_publications
    DROP CONSTRAINT traceability_publications_status_check;

ALTER TABLE traceability_publications
    ADD CONSTRAINT chk_publication_status
        CHECK (status IN ('PUBLISHED', 'REVOKED', 'SUPERSEDED')),
    ALTER COLUMN status SET DEFAULT 'PUBLISHED',
    ALTER COLUMN snapshot_sha256 DROP NOT NULL;
