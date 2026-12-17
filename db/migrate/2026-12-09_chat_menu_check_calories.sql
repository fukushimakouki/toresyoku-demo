-- チャット提案メニューの実施チェックに「実績セット数」と「連動する activity_log.id」を追加するマイグレーション。
-- 既存の toresyoku_demo データベース（MariaDB 10.4）に対して適用する。

USE toresyoku_demo;

ALTER TABLE chat_menu_check
  ADD COLUMN IF NOT EXISTS actual_sets INT NULL COMMENT '運動の実績セット数（食事は NULL）' AFTER done,
  ADD COLUMN IF NOT EXISTS activity_log_id BIGINT NULL COMMENT '実施チェックから自動作成した activity_log.id' AFTER actual_sets;

ALTER TABLE chat_menu_check
  ADD CONSTRAINT fk_chat_menu_check_activity
  FOREIGN KEY (activity_log_id) REFERENCES activity_log (id) ON DELETE SET NULL;

