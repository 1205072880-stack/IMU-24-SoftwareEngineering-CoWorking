-- Additive migration. The legacy coupon, user_coupon and order tables keep their data.
CREATE TABLE IF NOT EXISTS coupon_campaign (
    id BIGINT NOT NULL AUTO_INCREMENT,
    issuer ENUM('platform','merchant') NOT NULL,
    merchant_id BIGINT NULL,
    name VARCHAR(60) NOT NULL,
    description VARCHAR(500) NOT NULL,
    method ENUM('threshold','fixed','rate') NOT NULL,
    value INT UNSIGNED NOT NULL,
    min_cents INT UNSIGNED NOT NULL,
    cap_cents INT UNSIGNED NULL,
    total_count INT UNSIGNED NOT NULL,
    issued_count INT UNSIGNED NOT NULL DEFAULT 0,
    per_user INT UNSIGNED NOT NULL,
    claim_start DATETIME NOT NULL,
    claim_end DATETIME NOT NULL,
    valid_days INT UNSIGNED NOT NULL,
    use_until DATETIME NULL,
    audience ENUM('all','new','targeted') NOT NULL,
    stackable BOOLEAN NOT NULL,
    state ENUM('draft','published','paused','offline','void') NOT NULL DEFAULT 'draft',
    moderator_hold BOOLEAN NOT NULL DEFAULT FALSE,
    published_at DATETIME NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    version INT NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    KEY idx_campaign_owner (merchant_id, state, id),
    KEY idx_campaign_claim (state, claim_end, id),
    CONSTRAINT chk_campaign_stock CHECK (issued_count <= total_count)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS coupon_scope (
    campaign_id BIGINT NOT NULL,
    kind ENUM('canteen','merchant','dish','setmeal','student') NOT NULL,
    target_id BIGINT NOT NULL,
    PRIMARY KEY (campaign_id, kind, target_id),
    KEY idx_coupon_scope_target (kind, target_id, campaign_id),
    CONSTRAINT fk_coupon_scope_campaign FOREIGN KEY (campaign_id) REFERENCES coupon_campaign (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS coupon_ticket (
    id BIGINT NOT NULL AUTO_INCREMENT,
    campaign_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    source ENUM('claim','grant') NOT NULL,
    issuer_employee_id BIGINT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    acquired_at DATETIME NOT NULL,
    expires_at DATETIME NOT NULL,
    state ENUM('available','locked','used','expired','void') NOT NULL DEFAULT 'available',
    order_id BIGINT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_coupon_issue_request (campaign_id, user_id, source, request_key),
    KEY idx_coupon_ticket_user (user_id, state, expires_at, id),
    KEY idx_coupon_ticket_history (campaign_id, id),
    CONSTRAINT fk_coupon_ticket_campaign FOREIGN KEY (campaign_id) REFERENCES coupon_campaign (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS coupon_checkout (
    order_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
    subtotal_cents BIGINT NOT NULL,
    platform_cents BIGINT NOT NULL,
    merchant_cents BIGINT NOT NULL,
    deadline DATETIME NULL,
    PRIMARY KEY (order_id),
    UNIQUE KEY uq_coupon_checkout_request (user_id, request_key),
    KEY idx_coupon_checkout_deadline (deadline, order_id),
    CONSTRAINT fk_coupon_checkout_order FOREIGN KEY (order_id) REFERENCES orders (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS coupon_redemption (
    order_id BIGINT NOT NULL,
    issuer ENUM('platform','merchant') NOT NULL,
    campaign_id BIGINT NOT NULL,
    ticket_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    discount_cents BIGINT NOT NULL,
    rule_snapshot JSON NOT NULL,
    state ENUM('locked','used','released','returned','forfeited') NOT NULL,
    used_at DATETIME NULL,
    released_at DATETIME NULL,
    PRIMARY KEY (order_id, issuer),
    KEY idx_coupon_redemption_campaign (campaign_id, used_at, order_id),
    CONSTRAINT fk_coupon_redemption_order FOREIGN KEY (order_id) REFERENCES coupon_checkout (order_id),
    CONSTRAINT fk_coupon_redemption_ticket FOREIGN KEY (ticket_id) REFERENCES coupon_ticket (id),
    CONSTRAINT fk_coupon_redemption_campaign FOREIGN KEY (campaign_id) REFERENCES coupon_campaign (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS coupon_order_line (
    order_id BIGINT NOT NULL,
    line_id BIGINT NOT NULL,
    platform_cents BIGINT NOT NULL,
    merchant_cents BIGINT NOT NULL,
    refunded_quantity INT UNSIGNED NOT NULL DEFAULT 0,
    refunded_platform_cents BIGINT NOT NULL DEFAULT 0,
    refunded_merchant_cents BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (order_id, line_id),
    CONSTRAINT fk_coupon_order_line_order FOREIGN KEY (order_id) REFERENCES coupon_checkout (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS coupon_partial_refund (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    request_key CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    ledger_id BIGINT NOT NULL,
    amount_cents BIGINT NOT NULL,
    reason VARCHAR(150) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uq_coupon_refund_request (order_id, request_key),
    UNIQUE KEY uq_coupon_refund_ledger (ledger_id),
    CONSTRAINT fk_coupon_refund_order FOREIGN KEY (order_id) REFERENCES coupon_checkout (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS coupon_partial_refund_line (
    refund_id BIGINT NOT NULL,
    line_id BIGINT NOT NULL,
    quantity INT UNSIGNED NOT NULL,
    paid_cents BIGINT NOT NULL,
    platform_cents BIGINT NOT NULL,
    merchant_cents BIGINT NOT NULL,
    PRIMARY KEY (refund_id, line_id),
    CONSTRAINT fk_coupon_refund_line FOREIGN KEY (refund_id) REFERENCES coupon_partial_refund (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS coupon_operation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    campaign_id BIGINT NOT NULL,
    employee_id BIGINT NOT NULL,
    actor_role VARCHAR(12) NOT NULL,
    action VARCHAR(16) NOT NULL,
    reason VARCHAR(300) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_coupon_operation_history (campaign_id, id),
    CONSTRAINT fk_coupon_operation_campaign FOREIGN KEY (campaign_id) REFERENCES coupon_campaign (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
