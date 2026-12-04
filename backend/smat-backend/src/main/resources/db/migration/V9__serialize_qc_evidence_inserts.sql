-- Use the same plot row lock as QC until the evidence write commits.
CREATE FUNCTION lock_plot_for_qc_evidence() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_TABLE_NAME = 'farming_logs' THEN
        PERFORM id FROM plots WHERE id = NEW.plot_id FOR NO KEY UPDATE;
    ELSE
        PERFORM p.id
        FROM plots p
        JOIN farming_logs l ON l.plot_id = p.id
        WHERE l.id = NEW.farming_log_id
        FOR NO KEY UPDATE OF p;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER lock_qc_evidence_log
BEFORE INSERT ON farming_logs
FOR EACH ROW EXECUTE FUNCTION lock_plot_for_qc_evidence();

CREATE TRIGGER lock_qc_evidence_pesticide
BEFORE INSERT ON pesticide_applications
FOR EACH ROW EXECUTE FUNCTION lock_plot_for_qc_evidence();

CREATE TRIGGER lock_qc_evidence_photo
BEFORE INSERT ON farming_log_photos
FOR EACH ROW EXECUTE FUNCTION lock_plot_for_qc_evidence();

CREATE TRIGGER lock_qc_evidence_location
BEFORE INSERT ON farming_log_locations
FOR EACH ROW EXECUTE FUNCTION lock_plot_for_qc_evidence();
