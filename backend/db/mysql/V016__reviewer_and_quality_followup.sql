-- A reviewer can process applications and customer quality feedback, without IAM administration.
INSERT INTO roles(name, description, is_system_fixed)
 VALUES ('REVIEWER', 'Kiểm duyệt hồ sơ ứng tuyển và chất lượng dịch vụ', true);
INSERT INTO permissions(name, description) VALUES
 ('APPLICATION_REVIEW', 'Kiểm duyệt và tiếp nhận hồ sơ ứng tuyển'),
 ('QUALITY_REVIEW', 'Tiếp nhận và xử lý đánh giá chất lượng');
INSERT INTO role_permissions(role_name, permission_name) VALUES
 ('REVIEWER', 'APPLICATION_REVIEW'), ('REVIEWER', 'QUALITY_REVIEW'),
 ('ADMIN', 'APPLICATION_REVIEW'), ('ADMIN', 'QUALITY_REVIEW');

ALTER TABLE driver_review
 ADD COLUMN submitted_by VARCHAR(100) NULL,
 ADD COLUMN handling_status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
 ADD COLUMN corrective_action VARCHAR(2000) NULL,
 ADD COLUMN resolution VARCHAR(2000) NULL,
 ADD COLUMN handled_by VARCHAR(100) NULL,
 ADD COLUMN handled_at DATETIME(6) NULL,
 ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
 ADD CONSTRAINT driver_review_status_check CHECK (handling_status IN ('OPEN','IN_PROGRESS','RESOLVED'));
CREATE INDEX driver_review_queue ON driver_review(handling_status, created_at DESC, id DESC);
CREATE INDEX driver_review_created ON driver_review(created_at DESC, id DESC);
CREATE TABLE quality_review_actions (
 id CHAR(36) NOT NULL PRIMARY KEY,
 review_id CHAR(36) NOT NULL,
 from_status VARCHAR(20) NOT NULL,
 to_status VARCHAR(20) NOT NULL,
 corrective_action VARCHAR(2000) NOT NULL,
 resolution VARCHAR(2000) NULL,
 actor VARCHAR(100) NOT NULL,
 created_at DATETIME(6) NOT NULL,
 CONSTRAINT quality_review_action_fk FOREIGN KEY(review_id) REFERENCES driver_review(id),
 INDEX quality_review_action_history(review_id, created_at)
) ENGINE=InnoDB;
