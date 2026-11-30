-- CI 测试库结构补丁。
-- beer_competition_schema.sql 生成于 2026-11-07，之后线上通过手工 SQL 增加的结构需要在这里补齐，
-- 保证 CI 与部署流水线初始化出来的库结构和当前代码一致。
-- 新增结构变更时，优先重新生成 schema 文件；暂时无法重生成时，把幂等补丁追加到这里。
SET NAMES utf8mb4;

SET @patch_sql = (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE `competition` ADD COLUMN `home_featured` tinyint NOT NULL DEFAULT 0 COMMENT ''首页重点赛事：1 时优先展示在厂商端首页主位'' AFTER `logistics_visibility`',
              'DO 0')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'competition'
      AND column_name = 'home_featured'
);
PREPARE patch_stmt FROM @patch_sql;
EXECUTE patch_stmt;
DEALLOCATE PREPARE patch_stmt;

SET @patch_sql = (
    SELECT IF(COUNT(*) = 0,
              'ALTER TABLE `competition_fee_tier` ADD COLUMN `tier_price` DECIMAL(10,2) NULL COMMENT ''折后单价（元/款），阶梯价以金额为准'' AFTER `start_quantity`',
              'DO 0')
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = 'competition_fee_tier'
      AND column_name = 'tier_price'
);
PREPARE patch_stmt FROM @patch_sql;
EXECUTE patch_stmt;
DEALLOCATE PREPARE patch_stmt;
