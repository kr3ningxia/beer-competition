CREATE TABLE IF NOT EXISTS `round_table_advance_target` (
  `round_table_id` bigint NOT NULL COMMENT '评审桌ID',
  `category_id` bigint NOT NULL COMMENT '参赛组别ID',
  `target_count` int unsigned NOT NULL COMMENT '组别晋级名额',
  PRIMARY KEY (`round_table_id`, `category_id`),
  CONSTRAINT `fk_round_table_advance_target_table` FOREIGN KEY (`round_table_id`)
    REFERENCES `round_table` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='首轮评审桌组别晋级名额';
