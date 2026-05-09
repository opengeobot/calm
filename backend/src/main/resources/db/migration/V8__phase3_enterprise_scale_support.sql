-- 功能：Calm 第三阶段（10→100）企业级规模化支持表
-- 时间：2026-05-09
-- 作者：AxeXie

CREATE TABLE IF NOT EXISTS phase3_action_items (
    id BIGSERIAL PRIMARY KEY,
    action_code VARCHAR(64) NOT NULL UNIQUE,
    title VARCHAR(256) NOT NULL,
    action_type VARCHAR(32) NOT NULL,
    priority VARCHAR(16) NOT NULL DEFAULT 'P2',
    owner_role VARCHAR(64) NOT NULL,
    due_date DATE,
    status VARCHAR(16) NOT NULL DEFAULT 'TODO',
    acceptance_criteria TEXT NOT NULL DEFAULT '',
    notes TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
COMMENT ON TABLE phase3_action_items IS '第三阶段动作闭环表';
COMMENT ON COLUMN phase3_action_items.action_code IS '动作编号';
COMMENT ON COLUMN phase3_action_items.title IS '动作标题';
COMMENT ON COLUMN phase3_action_items.action_type IS '动作类型';
COMMENT ON COLUMN phase3_action_items.priority IS '优先级 P0/P1/P2';
COMMENT ON COLUMN phase3_action_items.owner_role IS '责任角色';
COMMENT ON COLUMN phase3_action_items.due_date IS '截止日期';
COMMENT ON COLUMN phase3_action_items.status IS '状态 TODO/DOING/DONE/BLOCKED';
COMMENT ON COLUMN phase3_action_items.acceptance_criteria IS '验收标准';
COMMENT ON COLUMN phase3_action_items.notes IS '补充说明';

INSERT INTO phase3_action_items (
    action_code, title, action_type, priority, owner_role, due_date, status, acceptance_criteria, notes
)
VALUES
    (
        'P3-ACT-001',
        '建立企业级任务路由策略并完成灰度验证',
        '路由',
        'P0',
        'PLATFORM_ARCHITECT',
        CURRENT_DATE + INTERVAL '10 day',
        'TODO',
        '跨部门路由成功率达到目标阈值并可回放',
        '对应12.3.A enterprise-routing'
    ),
    (
        'P3-ACT-002',
        '上线能力复用推荐与影响分析任务',
        '能力网络',
        'P1',
        'PLATFORM_ENGINEER',
        CURRENT_DATE + INTERVAL '16 day',
        'DOING',
        '复用推荐可用且影响分析覆盖关键流程',
        '对应12.3.B capability-network'
    ),
    (
        'P3-ACT-003',
        '打通企业级治理与月度评审自动化',
        '治理运营',
        'P1',
        'SECURITY_AUDITOR',
        CURRENT_DATE + INTERVAL '24 day',
        'TODO',
        '高风险审批命中率100%，月度评审包可自动产出',
        '对应12.3.D + 12.3.E'
    )
ON CONFLICT (action_code) DO NOTHING;
