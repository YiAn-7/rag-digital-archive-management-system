CREATE TABLE archive (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  title VARCHAR(200) NOT NULL,
  description TEXT NULL,
  category VARCHAR(100) NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
  current_version_id BIGINT NULL,
  created_by BIGINT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  row_version BIGINT NOT NULL DEFAULT 0,
  INDEX ix_archive_status_updated (status, updated_at),
  CONSTRAINT fk_archive_creator FOREIGN KEY (created_by) REFERENCES sys_user(id)
);
CREATE TABLE archive_file (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  storage_key CHAR(36) NOT NULL UNIQUE,
  sha256 CHAR(64) NOT NULL,
  size_bytes BIGINT NOT NULL,
  media_type VARCHAR(120) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE archive_version (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  archive_id BIGINT NOT NULL,
  version_number INT NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  file_id BIGINT NOT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
  uploaded_by BIGINT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  reviewed_by BIGINT NULL,
  reviewed_at TIMESTAMP NULL,
  UNIQUE KEY uq_archive_version (archive_id, version_number),
  INDEX ix_version_archive_status (archive_id, status, version_number),
  CONSTRAINT fk_version_archive FOREIGN KEY (archive_id) REFERENCES archive(id),
  CONSTRAINT fk_version_file FOREIGN KEY (file_id) REFERENCES archive_file(id),
  CONSTRAINT fk_version_uploader FOREIGN KEY (uploaded_by) REFERENCES sys_user(id),
  CONSTRAINT fk_version_reviewer FOREIGN KEY (reviewed_by) REFERENCES sys_user(id)
);
ALTER TABLE archive ADD CONSTRAINT fk_archive_current_version FOREIGN KEY (current_version_id) REFERENCES archive_version(id);
