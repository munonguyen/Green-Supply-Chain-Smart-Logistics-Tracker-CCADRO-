-- Keep closed applications/history; never choose or delete a duplicate automatically.
DROP PROCEDURE IF EXISTS verdant_check_open_applications;
DELIMITER $$
CREATE PROCEDURE verdant_check_open_applications()
BEGIN
    IF EXISTS (
        SELECT LOWER(TRIM(email)) FROM job_applications
        WHERE application_status NOT IN ('APPROVED_ONBOARDED','REJECTED','WITHDRAWN')
        GROUP BY LOWER(TRIM(email)) HAVING COUNT(*) > 1
    ) OR EXISTS (
        SELECT LOWER(TRIM(national_id)) FROM job_applications
        WHERE application_status NOT IN ('APPROVED_ONBOARDED','REJECTED','WITHDRAWN')
        GROUP BY LOWER(TRIM(national_id)) HAVING COUNT(*) > 1
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Reconcile duplicate open applications before V018; no records were removed';
    END IF;
END$$
DELIMITER ;
CALL verdant_check_open_applications();
DROP PROCEDURE verdant_check_open_applications;

ALTER TABLE job_applications
    ADD COLUMN active_email VARCHAR(100) GENERATED ALWAYS AS (
        CASE WHEN application_status NOT IN ('APPROVED_ONBOARDED','REJECTED','WITHDRAWN')
        THEN LOWER(TRIM(email)) ELSE NULL END
    ) STORED,
    ADD COLUMN active_national_id VARCHAR(30) GENERATED ALWAYS AS (
        CASE WHEN application_status NOT IN ('APPROVED_ONBOARDED','REJECTED','WITHDRAWN')
        THEN LOWER(TRIM(national_id)) ELSE NULL END
    ) STORED,
    ADD CONSTRAINT uq_application_active_email UNIQUE (active_email),
    ADD CONSTRAINT uq_application_active_national_id UNIQUE (active_national_id);

-- Legacy reviews remain identifiable by NULL trip_id; do not invent shipment links.
ALTER TABLE driver_review
    ADD COLUMN trip_id CHAR(36) NULL,
    ADD CONSTRAINT fk_driver_review_trip FOREIGN KEY (trip_id) REFERENCES trip(id),
    ADD CONSTRAINT uq_driver_review_trip_author UNIQUE (trip_id, submitted_by);
