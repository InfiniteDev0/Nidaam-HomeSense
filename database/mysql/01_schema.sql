-- =====================================================================
-- Nidaam HomeSense - MySQL transactional schema
-- MySQL 8.0+ (tested on 9.3)
--
-- Owns: credentials, customer profiles, devices, carts, wishlists, orders,
-- payments, and the churn / retention records produced by the admin workflows.
-- All DATETIME columns hold UTC.
--
-- Product references (product_id) point at MongoDB `products._id`. They are
-- deliberately not foreign keys: the catalogue lives in another database.
-- =====================================================================

CREATE DATABASE IF NOT EXISTS nidaam_homesense
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE nidaam_homesense;

-- ---------------------------------------------------------------------
-- Identity and profile
-- ---------------------------------------------------------------------
CREATE TABLE users (
  id                    BIGINT       NOT NULL AUTO_INCREMENT,
  email                 VARCHAR(190) NOT NULL,
  password_hash         VARCHAR(100) NOT NULL COMMENT 'BCrypt',
  full_name             VARCHAR(120) NOT NULL,
  role                  VARCHAR(20)  NOT NULL DEFAULT 'CUSTOMER',
  enabled               BOOLEAN      NOT NULL DEFAULT TRUE,
  failed_login_attempts INT          NOT NULL DEFAULT 0,
  locked_until          DATETIME     NULL,
  created_at            DATETIME     NOT NULL,
  last_login_at         DATETIME     NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_users_email (email),
  KEY idx_users_role_created (role, created_at),
  CONSTRAINT chk_users_role CHECK (role IN ('CUSTOMER', 'ADMIN'))
) ENGINE = InnoDB;

CREATE TABLE customer_profiles (
  user_id        BIGINT       NOT NULL,
  gender         VARCHAR(20)  NULL,
  date_of_birth  DATE         NULL,
  marital_status VARCHAR(20)  NULL,
  phone          VARCHAR(30)  NULL,
  address_line   VARCHAR(200) NULL,
  city           VARCHAR(80)  NULL,
  updated_at     DATETIME     NOT NULL,
  PRIMARY KEY (user_id),
  CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE user_preferred_categories (
  user_id  BIGINT      NOT NULL,
  category VARCHAR(40) NOT NULL COMMENT 'MongoDB categories._id',
  PRIMARY KEY (user_id, category),
  CONSTRAINT fk_pref_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- One row per browser/device a customer has signed in from.
CREATE TABLE user_devices (
  id              BIGINT      NOT NULL AUTO_INCREMENT,
  user_id         BIGINT      NOT NULL,
  device_key_hash CHAR(64)    NOT NULL COMMENT 'SHA-256 of the long-lived device cookie',
  device_type     VARCHAR(20) NOT NULL,
  browser         VARCHAR(40) NULL,
  os              VARCHAR(40) NULL,
  first_seen_at   DATETIME    NOT NULL,
  last_seen_at    DATETIME    NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_device_user_key (user_id, device_key_hash),
  CONSTRAINT fk_device_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- Running totals, updated in the same transaction as each order.
CREATE TABLE customer_metrics (
  user_id         BIGINT        NOT NULL,
  total_orders    INT           NOT NULL DEFAULT 0,
  total_spent     DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  avg_order_value DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  offers_redeemed INT           NOT NULL DEFAULT 0,
  first_order_at  DATETIME      NULL,
  last_order_at   DATETIME      NULL,
  updated_at      DATETIME      NOT NULL,
  PRIMARY KEY (user_id),
  CONSTRAINT fk_metrics_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- Cart and orders
-- ---------------------------------------------------------------------
CREATE TABLE carts (
  id         BIGINT   NOT NULL AUTO_INCREMENT,
  user_id    BIGINT   NOT NULL,
  updated_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_cart_user (user_id),
  CONSTRAINT fk_cart_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB;

CREATE TABLE cart_items (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  cart_id    BIGINT      NOT NULL,
  product_id VARCHAR(32) NOT NULL,
  quantity   INT         NOT NULL,
  added_at   DATETIME    NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_cart_product (cart_id, product_id),
  CONSTRAINT fk_item_cart FOREIGN KEY (cart_id) REFERENCES carts (id) ON DELETE CASCADE,
  CONSTRAINT chk_cart_qty CHECK (quantity > 0)
) ENGINE = InnoDB;

CREATE TABLE orders (
  id              BIGINT        NOT NULL AUTO_INCREMENT,
  order_number    VARCHAR(24)   NOT NULL,
  user_id         BIGINT        NOT NULL,
  status          VARCHAR(20)   NOT NULL,
  subtotal        DECIMAL(12,2) NOT NULL,
  discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  shipping_fee    DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  total           DECIMAL(12,2) NOT NULL,
  promo_code      VARCHAR(32)   NULL,
  payment_method  VARCHAR(30)   NOT NULL COMMENT 'Simulated; no payment data is collected',
  ship_full_name  VARCHAR(120)  NOT NULL,
  ship_phone      VARCHAR(30)   NOT NULL,
  ship_address    VARCHAR(200)  NOT NULL,
  ship_city       VARCHAR(80)   NOT NULL,
  placed_at       DATETIME      NOT NULL,
  delivered_at    DATETIME      NULL,
  cancelled_at    DATETIME      NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_number (order_number),
  KEY idx_order_user_date (user_id, placed_at),
  KEY idx_order_date (placed_at),
  CONSTRAINT fk_order_user FOREIGN KEY (user_id) REFERENCES users (id),
  CONSTRAINT chk_order_status CHECK (status IN ('CONFIRMED', 'DELIVERED', 'CANCELLED'))
) ENGINE = InnoDB;

CREATE TABLE order_items (
  id           BIGINT        NOT NULL AUTO_INCREMENT,
  order_id     BIGINT        NOT NULL,
  product_id   VARCHAR(32)   NOT NULL,
  product_name VARCHAR(160)  NOT NULL,
  category     VARCHAR(40)   NOT NULL,
  unit_price   DECIMAL(12,2) NOT NULL,
  quantity     INT           NOT NULL,
  line_total   DECIMAL(12,2) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_item_order (order_id),
  KEY idx_item_product (product_id),
  KEY idx_item_category (category),
  CONSTRAINT fk_oitem_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- One payment record per order. Checkout is simulated, so no card or wallet details are kept.
-- Card and mobile money are captured at checkout; cash on delivery stays PENDING until delivery.
CREATE TABLE payments (
  id          BIGINT        NOT NULL AUTO_INCREMENT,
  order_id    BIGINT        NOT NULL,
  method      VARCHAR(30)   NOT NULL,
  status      VARCHAR(20)   NOT NULL,
  amount      DECIMAL(12,2) NOT NULL,
  reference   VARCHAR(32)   NOT NULL,
  created_at  DATETIME      NOT NULL,
  updated_at  DATETIME      NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_payment_order (order_id),
  UNIQUE KEY uk_payment_reference (reference),
  KEY idx_payment_status (status),
  CONSTRAINT fk_payment_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
  CONSTRAINT chk_payment_status CHECK (status IN ('PENDING', 'PAID', 'REFUNDED', 'VOIDED'))
) ENGINE = InnoDB;

CREATE TABLE wishlist_items (
  user_id    BIGINT      NOT NULL,
  product_id VARCHAR(32) NOT NULL,
  added_at   DATETIME    NOT NULL,
  PRIMARY KEY (user_id, product_id),
  KEY idx_wishlist_product (product_id),
  CONSTRAINT fk_wishlist_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- Churn scoring
-- ---------------------------------------------------------------------
CREATE TABLE scoring_runs (
  id               BIGINT       NOT NULL AUTO_INCREMENT,
  model_version    VARCHAR(40)  NULL,
  triggered_by     VARCHAR(20)  NOT NULL,
  status           VARCHAR(20)  NOT NULL,
  started_at       DATETIME     NOT NULL,
  finished_at      DATETIME     NULL,
  customers_scored INT          NOT NULL DEFAULT 0,
  high_count       INT          NOT NULL DEFAULT 0,
  medium_count     INT          NOT NULL DEFAULT 0,
  low_count        INT          NOT NULL DEFAULT 0,
  offers_created   INT          NOT NULL DEFAULT 0,
  error_message    VARCHAR(500) NULL,
  PRIMARY KEY (id),
  KEY idx_run_status (status, id),
  CONSTRAINT chk_run_trigger CHECK (triggered_by IN ('MANUAL', 'SCHEDULED', 'STARTUP')),
  CONSTRAINT chk_run_status CHECK (status IN ('RUNNING', 'COMPLETED', 'FAILED'))
) ENGINE = InnoDB;

CREATE TABLE churn_predictions (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  run_id      BIGINT       NOT NULL,
  user_id     BIGINT       NOT NULL,
  probability DECIMAL(6,5) NOT NULL,
  risk_level  VARCHAR(10)  NOT NULL,
  days_inactive INT        NOT NULL DEFAULT 0 COMMENT 'Days since the last visit when scored',
  top_factors TEXT         NULL COMMENT 'JSON array of {label, impact}',
  scored_at   DATETIME     NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_prediction_run_user (run_id, user_id),
  KEY idx_prediction_filter (run_id, risk_level, probability),
  KEY idx_prediction_user (user_id, run_id),
  CONSTRAINT fk_pred_run FOREIGN KEY (run_id) REFERENCES scoring_runs (id) ON DELETE CASCADE,
  CONSTRAINT fk_pred_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT chk_pred_risk CHECK (risk_level IN ('HIGH', 'MEDIUM', 'LOW'))
) ENGINE = InnoDB;

-- ---------------------------------------------------------------------
-- Retention workflows
-- ---------------------------------------------------------------------
CREATE TABLE retention_campaigns (
  id               BIGINT       NOT NULL AUTO_INCREMENT,
  name             VARCHAR(120) NOT NULL,
  target_risk      VARCHAR(10)  NOT NULL COMMENT 'HIGH, MEDIUM, LOW or MIXED',
  discount_percent INT          NOT NULL,
  message          VARCHAR(400) NOT NULL,
  valid_days       INT          NOT NULL,
  trigger_type     VARCHAR(20)  NOT NULL,
  created_by       BIGINT       NULL COMMENT 'NULL for automated campaigns',
  recipients_count INT          NOT NULL DEFAULT 0,
  created_at       DATETIME     NOT NULL,
  PRIMARY KEY (id),
  KEY idx_campaign_date (created_at),
  CONSTRAINT fk_campaign_admin FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
  CONSTRAINT chk_campaign_trigger CHECK (trigger_type IN ('MANUAL', 'AUTOMATED')),
  CONSTRAINT chk_campaign_discount CHECK (discount_percent BETWEEN 1 AND 60)
) ENGINE = InnoDB;

CREATE TABLE promo_offers (
  id               BIGINT       NOT NULL AUTO_INCREMENT,
  code             VARCHAR(32)  NOT NULL,
  user_id          BIGINT       NOT NULL,
  campaign_id      BIGINT       NOT NULL,
  discount_percent INT          NOT NULL,
  message          VARCHAR(400) NOT NULL,
  status           VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
  is_read          BOOLEAN      NOT NULL DEFAULT FALSE,
  created_at       DATETIME     NOT NULL,
  expires_at       DATETIME     NOT NULL,
  redeemed_at      DATETIME     NULL,
  order_id         BIGINT       NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_offer_code (code),
  KEY idx_offer_user_status (user_id, status),
  KEY idx_offer_campaign (campaign_id),
  CONSTRAINT fk_offer_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_offer_campaign FOREIGN KEY (campaign_id) REFERENCES retention_campaigns (id) ON DELETE CASCADE,
  CONSTRAINT fk_offer_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE SET NULL,
  CONSTRAINT chk_offer_status CHECK (status IN ('ACTIVE', 'REDEEMED', 'EXPIRED'))
) ENGINE = InnoDB;

CREATE TABLE app_settings (
  setting_key   VARCHAR(60)  NOT NULL,
  setting_value VARCHAR(200) NOT NULL,
  updated_at    DATETIME     NOT NULL,
  PRIMARY KEY (setting_key)
) ENGINE = InnoDB;

INSERT INTO app_settings (setting_key, setting_value, updated_at) VALUES
  ('retention.auto.enabled',          'false', UTC_TIMESTAMP()),
  ('retention.auto.high_discount',    '15',    UTC_TIMESTAMP()),
  ('retention.auto.medium_discount',  '0',     UTC_TIMESTAMP()),
  ('retention.auto.valid_days',       '21',    UTC_TIMESTAMP()),
  ('retention.auto.cooldown_days',    '30',    UTC_TIMESTAMP());
