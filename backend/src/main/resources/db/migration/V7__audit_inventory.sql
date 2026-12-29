CREATE TABLE sys_audit_event (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  actor_id BIGINT NULL,
  action VARCHAR(64) NOT NULL,
  target_type VARCHAR(48) NOT NULL,
  target_id BIGINT NULL,
  result VARCHAR(16) NOT NULL,
  trace_id VARCHAR(64) NOT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  INDEX ix_audit_actor_created (actor_id, created_at),
  INDEX ix_audit_target_created (target_type, target_id, created_at),
  INDEX ix_audit_action_created (action, created_at),
  CONSTRAINT fk_audit_event_actor FOREIGN KEY (actor_id) REFERENCES sys_user(id),
  CONSTRAINT ck_audit_result CHECK (result IN ('SUCCESS','DENIED','FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sys_audit_citation (
  event_id BIGINT NOT NULL,
  chunk_id VARCHAR(256) NOT NULL,
  PRIMARY KEY (event_id, chunk_id),
  CONSTRAINT fk_audit_citation_event FOREIGN KEY (event_id) REFERENCES sys_audit_event(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE archive_inventory_check (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  archive_id BIGINT NOT NULL,
  version_id BIGINT NULL,
  check_type VARCHAR(24) NOT NULL,
  result VARCHAR(24) NOT NULL,
  note VARCHAR(1000) NULL,
  actor_id BIGINT NOT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  INDEX ix_inventory_archive_created (archive_id, created_at),
  CONSTRAINT fk_inventory_archive FOREIGN KEY (archive_id) REFERENCES archive(id),
  CONSTRAINT fk_inventory_version FOREIGN KEY (version_id) REFERENCES archive_version(id),
  CONSTRAINT fk_inventory_actor FOREIGN KEY (actor_id) REFERENCES sys_user(id),
  CONSTRAINT ck_inventory_type CHECK (check_type IN ('INVENTORY','EXCEPTION')),
  CONSTRAINT ck_inventory_result CHECK (result IN ('OK','MISSING','DAMAGED','MISMATCH'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
