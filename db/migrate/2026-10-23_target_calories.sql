-- 既存のDBに、ダッシュボードの1日の目標摂取カロリーを追加する。
-- 新しくDBを作る場合は db/schema.sql に含まれているため、このファイルは不要。

USE toresyoku_demo;

ALTER TABLE profile
  ADD COLUMN target_calories INT NULL
  COMMENT '1日の目標摂取カロリー。未設定なら NULL'
  AFTER target_date;

