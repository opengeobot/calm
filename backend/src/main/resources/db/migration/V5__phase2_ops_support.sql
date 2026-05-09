-- 功能：Calm 第二阶段运营与验收支持表
-- 时间：2026-05-09
-- 作者：AxeXie

CREATE TABLE IF NOT EXISTS phase2_action_items (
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
COMMENT ON TABLE phase2_action_items IS '第二阶段动作闭环表';
COMMENT ON COLUMN phase2_action_items.action_code IS '动作编号';
COMMENT ON COLUMN phase2_action_items.title IS '动作标题';
COMMENT ON COLUMN phase2_action_items.action_type IS '动作类型';
COMMENT ON COLUMN phase2_action_items.priority IS '优先级 P0/P1/P2';
COMMENT ON COLUMN phase2_action_items.owner_role IS '责任角色';
COMMENT ON COLUMN phase2_action_items.due_date IS '截止日期';
COMMENT ON COLUMN phase2_action_items.status IS '状态 TODO/DOING/DONE/BLOCKED';
COMMENT ON COLUMN phase2_action_items.acceptance_criteria IS '验收标准';
COMMENT ON COLUMN phase2_action_items.notes IS '补充说明';

INSERT INTO phase2_action_items (
    action_code, title, action_type, priority, owner_role, due_date, status, acceptance_criteria, notes
)
VALUES
    (
        'ACT-001',
        '补齐高风险节点审批漏拦截规则',
        '治理',
        'P0',
        'SECURITY_AUDITOR',
        CURRENT_DATE + INTERVAL '7 day',
        'TODO',
        '连续1周高风险审批命中率=100%',
        '来源于12.2阶段动作模板'
    ),
    (
        'ACT-002',
        '优化人工介入偏高的协作分支',
        '质量',
        'P1',
        'OPC_OWNER',
        CURRENT_DATE + INTERVAL '14 day',
        'DOING',
        '人工介入率下降到阈值以内',
        '优先处理高频失败节点'
    ),
    (
        'ACT-003',
        '新增能力复用推荐策略',
        '能力工厂',
        'P2',
        'PLATFORM_ENGINEER',
        CURRENT_DATE + INTERVAL '21 day',
        'TODO',
        '能力复用率达到40%及以上',
        '与能力图谱联动'
    )
ON CONFLICT (action_code) DO NOTHING;
