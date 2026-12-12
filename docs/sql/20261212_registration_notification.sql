-- 新报名即时通知：规则收件人配置与发送队列扩展
-- 执行前请先备份 beer_competition 数据库。
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS `migrate_registration_notification`;
DELIMITER $$
CREATE PROCEDURE `migrate_registration_notification`()
BEGIN
  -- 1) 比赛通知规则增加收件人类型和自定义邮箱
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'competition_notification_rule'
      AND column_name = 'recipient_type'
  ) THEN
    ALTER TABLE `competition_notification_rule`
      ADD COLUMN `recipient_type` varchar(32) NOT NULL DEFAULT 'PORTAL_ACCOUNT'
      COMMENT '收件人类型：PORTAL_ACCOUNT/CUSTOM_EMAIL' AFTER `enabled`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'competition_notification_rule'
      AND column_name = 'recipient_emails'
  ) THEN
    ALTER TABLE `competition_notification_rule`
      ADD COLUMN `recipient_emails` varchar(500) DEFAULT NULL
      COMMENT '自定义收件邮箱，逗号分隔' AFTER `recipient_type`;
  END IF;

  -- 2) 发送队列支持非厂商账号收件人
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'email_delivery'
      AND column_name = 'recipient_type'
  ) THEN
    ALTER TABLE `email_delivery`
      ADD COLUMN `recipient_type` varchar(32) NOT NULL DEFAULT 'PORTAL_ACCOUNT'
      COMMENT '收件人类型：PORTAL_ACCOUNT/CUSTOM_EMAIL' AFTER `event_code`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'email_delivery'
      AND column_name = 'dedup_key'
  ) THEN
    ALTER TABLE `email_delivery`
      ADD COLUMN `dedup_key` varchar(128) NOT NULL DEFAULT ''
      COMMENT '业务去重键，如 BATCH:420' AFTER `recipient_email_hash`;
  END IF;

  SET @ddl = (
    SELECT IF(IS_NULLABLE = 'NO',
      'ALTER TABLE `email_delivery` MODIFY COLUMN `recipient_account_id` bigint NULL COMMENT ''厂商账号ID；主办方邮箱通知为空''',
      'SELECT 1')
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'email_delivery'
      AND column_name = 'recipient_account_id'
  );
  PREPARE stmt FROM @ddl;
  EXECUTE stmt;
  DEALLOCATE PREPARE stmt;

  -- 3) 回填历史记录的批次维度去重键
  UPDATE `email_delivery`
     SET `dedup_key` = CONCAT('ACCOUNT:', `recipient_account_id`, ':', `result_version`)
   WHERE `dedup_key` = '' OR `dedup_key` IS NULL;

  -- 4) 唯一键从厂商账号维度改为邮箱+业务键维度
  SET @ddl = (
    SELECT IF(COUNT(*) > 0,
      'ALTER TABLE `email_delivery` DROP INDEX `uk_email_delivery_dedup`',
      'SELECT 1')
    FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'email_delivery'
      AND index_name = 'uk_email_delivery_dedup'
      AND column_name = 'recipient_account_id'
  );
  PREPARE stmt FROM @ddl;
  EXECUTE stmt;
  DEALLOCATE PREPARE stmt;

  SET @ddl = (
    SELECT IF(COUNT(*) = 0,
      'ALTER TABLE `email_delivery` ADD UNIQUE KEY `uk_email_delivery_dedup` (`competition_id`,`event_code`,`recipient_email_hash`,`dedup_key`)',
      'SELECT 1')
    FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'email_delivery'
      AND index_name = 'uk_email_delivery_dedup'
      AND column_name = 'dedup_key'
  );
  PREPARE stmt FROM @ddl;
  EXECUTE stmt;
  DEALLOCATE PREPARE stmt;
END$$
DELIMITER ;

CALL `migrate_registration_notification`();
DROP PROCEDURE `migrate_registration_notification`;

SELECT 'registration notification migration completed' AS migration_status;
SHOW COLUMNS FROM `competition_notification_rule` LIKE 'recipient%';
SHOW COLUMNS FROM `email_delivery` LIKE 'recipient%';
SHOW COLUMNS FROM `email_delivery` LIKE 'dedup_key';
SHOW INDEX FROM `email_delivery` WHERE Key_name = 'uk_email_delivery_dedup';
