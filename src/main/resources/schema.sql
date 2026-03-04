CREATE TABLE IF NOT EXISTS test_plan (
  id VARCHAR(36) PRIMARY KEY,
  name VARCHAR(255) NOT NULL,
  config_json TEXT,
  created_at DATETIME,
  updated_at DATETIME
);

CREATE TABLE IF NOT EXISTS run (
  run_id VARCHAR(36) PRIMARY KEY,
  plan_id VARCHAR(36),
  plan_name VARCHAR(255),
  status VARCHAR(20),
  started_at DATETIME(3),
  finished_at DATETIME(3),
  duration_seconds DOUBLE,
  phases_json TEXT,
  stats_total INT DEFAULT 0,
  stats_passed INT DEFAULT 0,
  stats_failed INT DEFAULT 0,
  stats_error INT DEFAULT 0,
  stats_skipped INT DEFAULT 0,
  report_dir VARCHAR(1024),
  log_tail TEXT,
  INDEX idx_plan_id (plan_id),
  INDEX idx_status (status),
  INDEX idx_started_at (started_at)
);
