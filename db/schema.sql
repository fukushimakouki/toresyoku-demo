-- トレ食 本番フェーズ スキーマ
--
-- 接続先は XAMPP に同梱の MariaDB。MySQL 8 だけの構文（utf8mb4_0900_ai_ci、
-- ネイティブ JSON 型など）は使わず、MySQL / MariaDB のどちらでも通る書き方にする。
--
-- 適用方法（XAMPP）:
--   1. XAMPP Control Panel で MySQL を Start
--   2. phpMyAdmin (http://localhost/phpmyadmin) → 上部「インポート」→ このファイルを選択 → 実行
--   ※ コマンドで入れる場合（PowerShell）:
--      Get-Content db/schema.sql | & "C:/xampp/mysql/bin/mysql.exe" -u root
--
-- テーブルを作り直したいときは DROP DATABASE toresyoku_demo; してから流し直す。
-- 工程が進むたびにこのファイルへテーブルを追記していく。

CREATE DATABASE IF NOT EXISTS toresyoku_demo
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;

USE toresyoku_demo;

-- ログインするアカウント。プロフィール・体重記録・提案履歴はこの id にぶら下げる。
CREATE TABLE IF NOT EXISTS `user` (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  login_id      VARCHAR(50)  NOT NULL COMMENT 'ログインに使う識別子',
  display_name  VARCHAR(50)  NOT NULL COMMENT '画面に出す名前',
  password_hash VARCHAR(100) NOT NULL COMMENT 'BCryptハッシュ。平文は保存しない',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_login_id (login_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- プロフィール。ユーザー1人につき1行（user_id が主キー）。
-- 体重はここに置かない。日々変わるので工程4の weight_log に一本化する。
CREATE TABLE IF NOT EXISTS profile (
  user_id     BIGINT       NOT NULL,
  height_cm   INT          NOT NULL,
  age         INT          NOT NULL,
  gender      VARCHAR(20)  NOT NULL,
  goal        VARCHAR(50)  NOT NULL COMMENT '体を絞りたい／筋肉をつけたい など',
  environment VARCHAR(50)  NOT NULL COMMENT '自宅（自重トレのみ）／ジムに通える など',
  activity_level VARCHAR(50) NULL COMMENT '普段の過ごし方。未選択なら NULL',
  allergy     VARCHAR(200) NOT NULL DEFAULT '' COMMENT 'アレルギー・苦手な食べ物',
  target_weight_kg DECIMAL(4,1) NULL COMMENT '目標体重。未設定なら NULL',
  target_date DATE         NULL     COMMENT '目標日。未設定なら NULL',
  target_calories INT      NULL     COMMENT '1日の目標摂取カロリー。未設定なら NULL',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id),
  CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 体重の記録。1日1件（同じ日に入れ直したら上書き）。
-- 提案画面で入力した体重もその日の記録として保存する。
CREATE TABLE IF NOT EXISTS weight_log (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  user_id    BIGINT       NOT NULL,
  logged_on  DATE         NOT NULL COMMENT '記録日',
  weight_kg  DECIMAL(4,1) NOT NULL COMMENT '0.1kg 単位',
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_weight_log_user_date (user_id, logged_on),
  CONSTRAINT fk_weight_log_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 1日分の歩数。空欄は行なし、0歩は0として保存する。
CREATE TABLE IF NOT EXISTS daily_step_log (
  user_id    BIGINT   NOT NULL,
  logged_on  DATE     NOT NULL COMMENT '記録日',
  steps      INT     NOT NULL COMMENT '歩数。0〜100000',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, logged_on),
  CONSTRAINT fk_daily_step_log_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 提案の履歴。1日に何度でも作れるので、日付での一意制約は付けない。
-- 提案そのものは Gemini が返した JSON を加工せずそのまま content に入れる。
-- 運動・食事をテーブルに分けるのは、実施チェック（工程7）で必要になってからでよい。
CREATE TABLE IF NOT EXISTS suggestion (
  id           BIGINT       NOT NULL AUTO_INCREMENT,
  user_id      BIGINT       NOT NULL,
  suggested_on DATE         NOT NULL,
  situation    VARCHAR(300) NOT NULL COMMENT 'そのとき入力した今日の状況',
  weight_kg    DECIMAL(4,1) NOT NULL COMMENT 'そのときの体重',
  source       VARCHAR(20)  NOT NULL COMMENT 'ai / fallback / mock のどれで出たか',
  content      TEXT         NOT NULL COMMENT '提案JSON（training / meal / comment）',
  note         VARCHAR(1000) NOT NULL DEFAULT '' COMMENT '振り返りメモ。次の提案の文脈にも入れる',
  created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_suggestion_user_created (user_id, created_at),
  CONSTRAINT fk_suggestion_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 運動の実施記録。提案JSONの training 配列の項目ごとに1行。
-- 「チェックして保存」を押した提案にだけ行ができる。押していない提案は集計の分母にも入れない
-- （記録し忘れただけで達成率が下がると、数字が実態を表さなくなるため）。
CREATE TABLE IF NOT EXISTS training_log (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  user_id       BIGINT       NOT NULL,
  suggestion_id BIGINT       NOT NULL,
  item_index    INT          NOT NULL COMMENT '提案JSONの training 配列の何番目か（0始まり）',
  item_name     VARCHAR(200) NOT NULL COMMENT '種目名。提案JSONが読めなくなっても集計できるよう写しておく',
  done          TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '1ならやった',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_training_log_item (suggestion_id, item_index),
  KEY idx_training_log_user (user_id, created_at),
  CONSTRAINT fk_training_log_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE,
  CONSTRAINT fk_training_log_suggestion FOREIGN KEY (suggestion_id) REFERENCES suggestion (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 食事の実施記録。朝・昼・夕の3枠それぞれで1行。枠は提案JSONの meal のキーに合わせる。
CREATE TABLE IF NOT EXISTS meal_log (
  id            BIGINT      NOT NULL AUTO_INCREMENT,
  user_id       BIGINT      NOT NULL,
  suggestion_id BIGINT      NOT NULL,
  slot          VARCHAR(10) NOT NULL COMMENT 'breakfast / lunch / dinner',
  done          TINYINT(1)  NOT NULL DEFAULT 0 COMMENT '1なら提案どおり食べた',
  created_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_meal_log_item (suggestion_id, slot),
  KEY idx_meal_log_user (user_id, created_at),
  CONSTRAINT fk_meal_log_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE,
  CONSTRAINT fk_meal_log_suggestion FOREIGN KEY (suggestion_id) REFERENCES suggestion (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- 実際に食べたもの・やった運動の記録（提案とは別に、自分で付ける日記）。
-- 食事(MEAL)と運動(TRAINING)を kind で分けて1テーブルに入れる。
-- 食事だけ使う列（meal_type, quantity）と運動だけ使う列（minutes, sets, reps）は、もう片方では NULL。
-- ダッシュボードの「記録する」から入れた行は名前とカロリーだけで、他の列は空のまま。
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
  protein_g       DECIMAL(6,1) NULL COMMENT '食事だけ。タンパク質（g、0.1g単位）。未入力は NULL',
  fat_g           DECIMAL(6,1) NULL COMMENT '食事だけ。脂質（g）',
  carbohydrates_g DECIMAL(6,1) NULL COMMENT '食事だけ。炭水化物（g）',
  fiber_g         DECIMAL(6,1) NULL COMMENT '食事だけ。食物繊維（g）',
  salt_g          DECIMAL(6,1) NULL COMMENT '食事だけ。塩分（g）',
  created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_activity_log_user_date (user_id, kind, recorded_on),
  CONSTRAINT fk_activity_log_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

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

-- チャット提案メニューの実施チェック。chat_exchange のメニュー項目ごとに1行。
-- 「実施チェックを保存」した提案にだけ行ができる。未記録の提案は達成率の分母に入れない
-- （記録し忘れただけで達成率が下がらないようにするため）。
CREATE TABLE IF NOT EXISTS chat_menu_check (
  id              BIGINT       NOT NULL AUTO_INCREMENT,
  user_id         BIGINT       NOT NULL,
  exchange_id     BIGINT       NOT NULL COMMENT 'chat_exchange.id',
  item_key        VARCHAR(20)  NOT NULL COMMENT 'meal: breakfast/lunch/dinner, workout: 0/1/2...',
  item_name       VARCHAR(200) NOT NULL COMMENT '種目名または食事区分（朝食/昼食/夕食）',
  done            TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '1なら実施済み',
  actual_sets     INT          NULL COMMENT '運動の実績セット数（食事は NULL）',
  activity_log_id BIGINT       NULL COMMENT '実施チェックから自動作成した activity_log.id',
  created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_chat_menu_check_item (exchange_id, item_key),
  KEY idx_chat_menu_check_user (user_id, created_at),
  CONSTRAINT fk_chat_menu_check_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE,
  CONSTRAINT fk_chat_menu_check_exchange FOREIGN KEY (exchange_id) REFERENCES chat_exchange (id) ON DELETE CASCADE,
  CONSTRAINT fk_chat_menu_check_activity FOREIGN KEY (activity_log_id) REFERENCES activity_log (id) ON DELETE SET NULL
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

