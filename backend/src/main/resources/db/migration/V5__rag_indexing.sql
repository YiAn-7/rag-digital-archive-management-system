CREATE TABLE rag_index_job (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  version_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  retry_count INT NOT NULL DEFAULT 0,
  error_summary VARCHAR(500) NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  started_at TIMESTAMP(6) NULL,
  finished_at TIMESTAMP(6) NULL,
  active_version_id BIGINT GENERATED ALWAYS AS
    (CASE WHEN status IN ('PENDING','RUNNING') THEN version_id ELSE NULL END) STORED,
  UNIQUE KEY uq_rag_job_active_version (active_version_id),
  UNIQUE KEY uq_rag_job_id_version (id, version_id),
  INDEX ix_rag_job_status_created (status, created_at),
  CONSTRAINT fk_rag_job_version FOREIGN KEY (version_id) REFERENCES archive_version(id),
  CONSTRAINT ck_rag_job_status CHECK (status IN ('PENDING','RUNNING','SUCCEEDED','FAILED')),
  CONSTRAINT ck_rag_job_retry CHECK (retry_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE rag_chunk_metadata (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  version_id BIGINT NOT NULL,
  job_id BIGINT NOT NULL,
  chunk_index INT NOT NULL,
  page_number INT NOT NULL,
  paragraph_start INT NOT NULL,
  paragraph_end INT NOT NULL,
  content_hash CHAR(64) NOT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE KEY uq_rag_chunk_position (version_id, chunk_index),
  INDEX ix_rag_chunk_version_hash (version_id, content_hash),
  CONSTRAINT fk_rag_chunk_version FOREIGN KEY (version_id) REFERENCES archive_version(id),
  CONSTRAINT fk_rag_chunk_job_version FOREIGN KEY (job_id, version_id) REFERENCES rag_index_job(id, version_id),
  CONSTRAINT ck_rag_chunk_position CHECK (chunk_index >= 0 AND page_number > 0 AND paragraph_start > 0 AND paragraph_end >= paragraph_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
