-- 功能：Phase3 血缘演示数据集（customer_orders）
-- 时间：2026-05-10
-- 作者：AxeXie

CREATE TABLE IF NOT EXISTS customer_orders (
    id BIGSERIAL PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL UNIQUE,
    customer_id VARCHAR(64) NOT NULL,
    amount NUMERIC(12,2) NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_customer_orders_customer_id ON customer_orders(customer_id);

INSERT INTO customer_orders (order_id, customer_id, amount)
VALUES
    ('O1001', 'C0001', 128.00),
    ('O1002', 'C0002', 256.50),
    ('O1003', 'C0003', 64.00)
ON CONFLICT (order_id) DO NOTHING;

