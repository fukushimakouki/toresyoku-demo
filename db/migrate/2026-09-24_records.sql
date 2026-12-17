-- 2026-09-24 以前の db/schema.sql を流したDBを、データを残したまま最新にする。
-- （isonaga ブランチから移植した「記録・ダッシュボード・目標体重・履歴メモ」の分）
--
-- 新しくDBを作る人は db/schema.sql だけでよい（この内容は入っている）。
-- 2回流すと「Duplicate column name」で止まるが、1回目で済んでいるので気にしなくてよい。
--
-- 適用方法（PowerShell）:
--   Get-Content db/migrate/2026-09-24_records.sql | & "C:/xampp/mysql/bin/mysql.exe" -u root

USE toresyoku_demo;

ALTER TABLE profile
  ADD COLUMN target_weight_kg DECIMAL(4,1) NULL COMMENT '目標体重。未設定なら NULL' AFTER allergy,
  ADD COLUMN target_date DATE NULL COMMENT '目標日。未設定なら NULL' AFTER target_weight_kg;

ALTER TABLE suggestion
  ADD COLUMN note VARCHAR(1000) NOT NULL DEFAULT '' COMMENT '振り返りメモ。次の提案の文脈にも入れる' AFTER content;

CREATE TABLE IF NOT EXISTS activity_log (
  id          BIGINT        NOT NULL AUTO_INCREMENT,
  user_id     BIGINT        NOT NULL,
  kind        VARCHAR(10)   NOT NULL COMMENT 'MEAL / TRAINING',
  recorded_on DATE          NOT NULL COMMENT '記録日',
  title       VARCHAR(100)  NOT NULL COMMENT '食べたもの・運動の名前',
  detail      VARCHAR(1000) NOT NULL DEFAULT '' COMMENT 'メモ',
  meal_type   VARCHAR(10)   NULL COMMENT '朝食 / 昼食 / 夕食 / 間食。区分なしは NULL',
  quantity    VARCHAR(100)  NULL COMMENT '食事の量',
  minutes     INT           NULL COMMENT '運動の時間（分）',
  sets        INT           NULL,
  reps        INT           NULL,
  calories    INT           NULL COMMENT '摂取（食事）または消費（運動）kcal。未入力は NULL で集計に入れない',
  created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_activity_log_user_date (user_id, kind, recorded_on),
  CONSTRAINT fk_activity_log_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

