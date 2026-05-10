-- 功能：Phase3 跨部门维度（org_code）
-- 时间：2026-05-10
-- 作者：AxeXie

ALTER TABLE opc_jobs
ADD COLUMN IF NOT EXISTS org_code VARCHAR(64) NOT NULL DEFAULT 'default';

CREATE INDEX IF NOT EXISTS idx_opc_jobs_org_code_created_at ON opc_jobs(org_code, created_at DESC);

