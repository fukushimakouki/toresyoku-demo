-- 既存のDBに、普段の過ごし方と日別の歩数を追加する。
-- 新規DBには db/schema.sql を使用する。この移行は既存DBに一度だけ適用する。

USE toresyoku_demo;

ALTER TABLE profile
  ADD COLUMN activity_level VARCHAR(50) NULL
  COMMENT '普段の過ごし方。未選択なら NULL'
  AFTER environment;

CREATE TABLE IF NOT EXISTS daily_step_log (
  user_id    BIGINT   NOT NULL,
  logged_on  DATE     NOT NULL COMMENT '記録日',
  steps      INT     NOT NULL COMMENT '歩数。0〜100000',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, logged_on),
  CONSTRAINT fk_daily_step_log_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

