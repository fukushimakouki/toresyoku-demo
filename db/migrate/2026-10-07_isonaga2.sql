-- 2026-10-07 より前の db/schema.sql を流したDBを、データを残したまま最新にする。
-- （isonaga ブランチから2回目に移植した「食事の栄養素」「チャット履歴」「参考動画」の分）
--
-- 新しくDBを作る人は db/schema.sql だけでよい（この内容は入っている）。
-- 2回流すと「Duplicate column name」で止まるが、1回目で済んでいるので気にしなくてよい。
--
-- 適用方法（PowerShell）:
--   Get-Content db/migrate/2026-10-07_isonaga2.sql | & "C:/xampp/mysql/bin/mysql.exe" -u root

USE toresyoku_demo;

ALTER TABLE activity_log
  ADD COLUMN protein_g       DECIMAL(6,1) NULL COMMENT '食事だけ。タンパク質（g、0.1g単位）。未入力は NULL' AFTER calories,
  ADD COLUMN fat_g           DECIMAL(6,1) NULL COMMENT '食事だけ。脂質（g）' AFTER protein_g,
  ADD COLUMN carbohydrates_g DECIMAL(6,1) NULL COMMENT '食事だけ。炭水化物（g）' AFTER fat_g,
  ADD COLUMN fiber_g         DECIMAL(6,1) NULL COMMENT '食事だけ。食物繊維（g）' AFTER carbohydrates_g,
  ADD COLUMN salt_g          DECIMAL(6,1) NULL COMMENT '食事だけ。塩分（g）' AFTER fiber_g;

-- ダッシュボードの食事・運動チャットの会話。相談1つと AI の返答1つを1行にする。
-- 画面を開き直しても続きから話せるよう、直近の数往復を次の相談の文脈として AI に渡す。
-- 会話の文脈は画面から受け取らず、ここから読む（画面の値は書き換えられるため）。
CREATE TABLE IF NOT EXISTS chat_exchange (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  user_id    BIGINT       NOT NULL,
  topic      VARCHAR(10)  NOT NULL COMMENT 'meal / workout',
  message    TEXT         NOT NULL COMMENT 'ユーザーの相談',
  reply      TEXT         NOT NULL COMMENT 'AI の返答',
  sample     TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '1ならモック（サンプル）の返答',
  menu_json  TEXT         NULL COMMENT '返答に含まれた献立・運動（JSON）。参考動画を探すのに使う。無ければ NULL',
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_chat_exchange_user_topic (user_id, topic, id),
  CONSTRAINT fk_chat_exchange_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 参考動画の検索結果。YouTube の検索は無料枠が1日100回ほどしかないので、
-- 同じ献立・種目は7日間ここから返し、API を呼ばない（期限は YoutubeVideoService）。
-- 見つからなかった（video_id が NULL）という結果も残し、同じ検索を繰り返さない。
CREATE TABLE IF NOT EXISTS video_cache (
  kind       VARCHAR(10)  NOT NULL COMMENT 'meal / workout',
  query      VARCHAR(160) NOT NULL COMMENT '献立名・種目名（前後の空白を除き、連続する空白は1つにしたもの）',
  video_id   VARCHAR(11)  NULL     COMMENT 'YouTube の動画 ID。見つからなければ NULL',
  title      VARCHAR(200) NULL,
  channel    VARCHAR(200) NULL,
  view_count BIGINT       NULL,
  fetched_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (kind, query)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

