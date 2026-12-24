CREATE TABLE loan_request (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  archive_id BIGINT NOT NULL,
  version_id BIGINT NULL,
  renewal_of BIGINT NULL,
  reason VARCHAR(1000) NOT NULL,
  status VARCHAR(32) NOT NULL,
  row_version BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  INDEX ix_loan_owner_created (user_id, created_at),
  INDEX ix_loan_status_created (status, created_at),
  INDEX ix_loan_renewal_status (renewal_of, status),
  CONSTRAINT fk_loan_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_loan_archive FOREIGN KEY (archive_id) REFERENCES archive(id),
  CONSTRAINT fk_loan_version FOREIGN KEY (version_id) REFERENCES archive_version(id),
  CONSTRAINT fk_loan_renewal FOREIGN KEY (renewal_of) REFERENCES loan_request(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE loan_approval (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  loan_id BIGINT NOT NULL,
  stage VARCHAR(16) NOT NULL,
  decision VARCHAR(16) NOT NULL,
  approver_id BIGINT NOT NULL,
  comment VARCHAR(1000) NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE KEY uq_loan_stage (loan_id, stage),
  CONSTRAINT fk_approval_loan FOREIGN KEY (loan_id) REFERENCES loan_request(id),
  CONSTRAINT fk_approval_user FOREIGN KEY (approver_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE archive_grant (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  loan_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  archive_id BIGINT NOT NULL,
  version_id BIGINT NULL,
  starts_at TIMESTAMP(6) NOT NULL,
  expires_at TIMESTAMP(6) NOT NULL,
  revoked_at TIMESTAMP(6) NULL,
  revoked_by BIGINT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE KEY uq_grant_loan (loan_id),
  INDEX ix_grant_access (user_id, archive_id, expires_at, revoked_at),
  CONSTRAINT fk_grant_loan FOREIGN KEY (loan_id) REFERENCES loan_request(id),
  CONSTRAINT fk_grant_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_grant_archive FOREIGN KEY (archive_id) REFERENCES archive(id),
  CONSTRAINT fk_grant_version FOREIGN KEY (version_id) REFERENCES archive_version(id),
  CONSTRAINT fk_grant_revoker FOREIGN KEY (revoked_by) REFERENCES sys_user(id),
  CONSTRAINT ck_grant_range CHECK (expires_at > starts_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE loan_audit (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  loan_id BIGINT NOT NULL,
  event VARCHAR(32) NOT NULL,
  actor_id BIGINT NOT NULL,
  detail VARCHAR(1000) NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  INDEX ix_loan_audit (loan_id, created_at),
  CONSTRAINT fk_audit_loan FOREIGN KEY (loan_id) REFERENCES loan_request(id),
  CONSTRAINT fk_audit_actor FOREIGN KEY (actor_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
