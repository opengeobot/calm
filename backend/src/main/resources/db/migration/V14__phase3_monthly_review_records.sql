-- 功能：Phase3 月度评审自动产出记录
-- 时间：2026-05-10
-- 作者：AxeXie

CREATE TABLE IF NOT EXISTS phase3_review_reports (
    id BIGSERIAL PRIMARY KEY,
    report_code VARCHAR(96) NOT NULL UNIQUE,
    window_days INTEGER NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'CREATED',
    summary TEXT NOT NULL,
    payload JSONB NOT NULL,
    created_by VARCHAR(64) NOT NULL DEFAULT 'system',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

