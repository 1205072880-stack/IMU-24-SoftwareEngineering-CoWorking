-- Apply once to the selected database after reggie.sql; never switches schemas.
ALTER TABLE employee MODIFY password varchar(255) NOT NULL;
UPDATE employee SET role='admin' WHERE id=1 AND username='admin' AND role='staff';
ALTER TABLE user ADD COLUMN password_hash varchar(255) NULL,
 ADD COLUMN token_version int NOT NULL DEFAULT 0,
 ADD UNIQUE KEY uk_user_phone (phone),
 ADD CONSTRAINT chk_wallet_nonnegative CHECK (balance >= 0);
ALTER TABLE category ADD COLUMN merchant_id bigint NULL,
 ADD KEY idx_category_merchant (merchant_id);
ALTER TABLE balance_record ADD COLUMN operator_id bigint NULL,
 ADD COLUMN operator_type varchar(20) NULL,
 ADD COLUMN request_key varchar(100) NULL,
 ADD UNIQUE KEY uk_order_ledger (order_id,type),
 ADD UNIQUE KEY uk_adjust_request (request_key);
ALTER TABLE user_preference
 ADD COLUMN dish_id bigint NULL,
 ADD COLUMN preference_score decimal(5,2) NOT NULL DEFAULT 0,
 ADD COLUMN order_count int NOT NULL DEFAULT 0,
 ADD COLUMN last_order_time datetime NULL,
 ADD COLUMN create_time datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
 MODIFY preference_type varchar(50) NULL,
 MODIFY preference_value varchar(200) NULL,
 ADD UNIQUE KEY uk_user_dish (user_id,dish_id);
ALTER TABLE orders MODIFY status int NOT NULL DEFAULT 1 COMMENT '1待付款 2待接单 3制作中 4待取餐 5已完成 6已取消';
ALTER TABLE orders MODIFY pay_method int NOT NULL DEFAULT 3 COMMENT '3本地钱包';
