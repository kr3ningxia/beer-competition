ALTER TABLE competition
  ADD COLUMN first_entry_free tinyint NOT NULL DEFAULT 0 COMMENT '首款免费',
  ADD COLUMN buy_quantity int NOT NULL DEFAULT 0 COMMENT '同单每组收费款数',
  ADD COLUMN gift_quantity int NOT NULL DEFAULT 0 COMMENT '同单每组赠送款数';

ALTER TABLE entry_payment
  ADD COLUMN promotion_type varchar(16) DEFAULT NULL COMMENT '报名优惠类型',
  ADD COLUMN promotion_group int DEFAULT NULL COMMENT '同单报送分组';

ALTER TABLE entry_refund
  ADD COLUMN related_gift_entry_ids varchar(512) DEFAULT NULL COMMENT '随退款退出的赠送酒款';
