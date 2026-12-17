-- チャット提案メニューの実施チェック機能（chat_menu_check）を追加するマイグレーション。
-- 既存の toresyoku_demo データベースに対してそのまま適用できる（CREATE TABLE IF NOT EXISTS）。

USE toresyoku_demo;

CREATE TABLE IF NOT EXISTS chat_menu_check (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  user_id     BIGINT       NOT NULL,
  exchange_id BIGINT       NOT NULL COMMENT 'chat_exchange.id',
  item_key    VARCHAR(20)  NOT NULL COMMENT 'meal: breakfast/lunch/dinner, workout: 0/1/2...',
  item_name   VARCHAR(200) NOT NULL COMMENT '種目名または食事区分（朝食/昼食/夕食）',
  done        TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '1なら実施済み',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_chat_menu_check_item (exchange_id, item_key),
  KEY idx_chat_menu_check_user (user_id, created_at),
  CONSTRAINT fk_chat_menu_check_user FOREIGN KEY (user_id) REFERENCES `user` (id) ON DELETE CASCADE,
  CONSTRAINT fk_chat_menu_check_exchange FOREIGN KEY (exchange_id) REFERENCES chat_exchange (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

