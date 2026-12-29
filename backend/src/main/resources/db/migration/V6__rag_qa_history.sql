CREATE TABLE rag_qa_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  question VARCHAR(2000) NOT NULL,
  answer TEXT NOT NULL,
  model_id VARCHAR(128) NOT NULL,
  duration_ms BIGINT NOT NULL,
  refused BOOLEAN NOT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  INDEX ix_rag_qa_user_created (user_id, created_at),
  CONSTRAINT fk_rag_qa_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT ck_rag_qa_duration CHECK (duration_ms >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE rag_qa_citation (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  qa_id BIGINT NOT NULL,
  archive_id BIGINT NOT NULL,
  version_id BIGINT NOT NULL,
  chunk_id VARCHAR(256) NOT NULL,
  quote TEXT NOT NULL,
  page_number INT NOT NULL,
  paragraph_start INT NOT NULL,
  paragraph_end INT NOT NULL,
  INDEX ix_rag_qa_citation_record (qa_id),
  INDEX ix_rag_qa_citation_archive_version (archive_id, version_id),
  CONSTRAINT fk_rag_qa_citation_record FOREIGN KEY (qa_id) REFERENCES rag_qa_record(id),
  CONSTRAINT fk_rag_qa_citation_archive FOREIGN KEY (archive_id) REFERENCES archive(id),
  CONSTRAINT fk_rag_qa_citation_version FOREIGN KEY (version_id) REFERENCES archive_version(id),
  CONSTRAINT ck_rag_qa_citation_position CHECK (page_number > 0 AND paragraph_start > 0 AND paragraph_end >= paragraph_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
