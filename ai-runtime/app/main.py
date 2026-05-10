from __future__ import annotations

import os
import re
import time
from dataclasses import dataclass
from datetime import datetime, timezone
from typing import Any

import psycopg
from fastapi import FastAPI
from pydantic import BaseModel, Field


class RuntimeRequest(BaseModel):
    jobCode: str
    rule: str = "null_check"
    dataset: str = "customer_profile"
    action: str = "repair"
    toolCode: str | None = None
    sql: str | None = None
    targetColumn: str | None = None
    limit: int | None = None
    rollbackTargetJobCode: str | None = None
    memoryContext: list[dict[str, Any]] = Field(default_factory=list)


app = FastAPI(title="calm-ai-runtime", version="0.2.0")


@dataclass(frozen=True)
class DbConfig:
    host: str
    port: int
    name: str
    user: str
    password: str
    schema: str


def utc_now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def db_config_from_env() -> DbConfig | None:
    host = os.getenv("CALM_DB_HOST", "").strip()
    if not host:
        return None
    port = int(os.getenv("CALM_DB_PORT", "5432"))
    name = os.getenv("CALM_DB_NAME", "calm")
    user = os.getenv("CALM_DB_USER", "calm")
    password = os.getenv("CALM_DB_PASSWORD", "calm")
    schema = os.getenv("CALM_DB_SCHEMA", "calm_app")
    return DbConfig(host=host, port=port, name=name, user=user, password=password, schema=schema)


def open_conn(cfg: DbConfig) -> psycopg.Connection:
    conn = psycopg.connect(
        host=cfg.host,
        port=cfg.port,
        dbname=cfg.name,
        user=cfg.user,
        password=cfg.password,
        options=f"-c search_path={cfg.schema}",
        autocommit=False,
    )
    return conn


def simulate(payload: RuntimeRequest, *, duration_ms: int = 1200) -> dict[str, Any]:
    steps = [
        {"step": "identify_issue", "result": "SUCCESS"},
        {"step": "generate_fix", "result": "SUCCESS"},
        {"step": "apply_fix", "result": "SUCCESS"},
    ]
    return {
        "jobCode": payload.jobCode,
        "status": "SUCCESS",
        "toolCode": payload.toolCode or "data_quality_tool",
        "dataset": payload.dataset,
        "rule": payload.rule,
        "action": payload.action,
        "steps": steps,
        "successRate": 100,
        "manualCorrectionRate": 8,
        "durationMs": duration_ms,
        "qualityImprovement": 35,
        "riskEvents": 0,
        "generatedAt": utc_now_iso(),
        "mode": "SIMULATED",
    }


def to_int(value: Any, default: int) -> int:
    try:
        return int(value)
    except Exception:
        return default


def audit_sql(sql: str) -> tuple[bool, str]:
    normalized = re.sub(r"\s+", " ", sql.strip()).strip().rstrip(";")
    if not normalized:
        return False, "empty_sql"
    if ";" in normalized:
        return False, "multi_statement_forbidden"
    lowered = normalized.lower()
    if not lowered.startswith(("select ", "with ", "explain ")):
        return False, "only_select_or_explain_allowed"
    forbidden = [
        " insert ",
        " update ",
        " delete ",
        " drop ",
        " alter ",
        " create ",
        " truncate ",
        " grant ",
        " revoke ",
        " copy ",
        " call ",
        " do ",
    ]
    padded = f" {lowered} "
    if any(token in padded for token in forbidden):
        return False, "mutating_sql_forbidden"
    return True, normalized


def ensure_limit(sql: str, limit: int) -> str:
    lowered = sql.lower()
    if re.search(r"\blimit\b", lowered):
        return sql
    return f"{sql} LIMIT {limit}"


def run_sql_agent(conn: psycopg.Connection, payload: RuntimeRequest) -> dict[str, Any]:
    raw_sql = payload.sql or payload.rule
    ok, audited = audit_sql(raw_sql)
    t0 = time.time()
    if not ok:
        duration_ms = int((time.time() - t0) * 1000)
        return {
            "jobCode": payload.jobCode,
            "status": "FAILED",
            "toolCode": "sql_tool",
            "dataset": payload.dataset,
            "rule": payload.rule,
            "action": payload.action,
            "steps": [{"step": "sql_audit", "result": "DENIED", "detail": {"reason": audited}}],
            "successRate": 0,
            "manualCorrectionRate": 100,
            "durationMs": duration_ms,
            "qualityImprovement": 0,
            "riskEvents": 1,
            "generatedAt": utc_now_iso(),
            "mode": "DB",
        }

    limit = payload.limit if payload.limit is not None else 50
    sql = ensure_limit(audited, limit) if audited.lower().startswith(("select ", "with ")) else audited
    with conn.cursor() as cur:
        cur.execute(sql)
        rows: list[list[Any]] = []
        cols: list[str] = []
        if cur.description:
            cols = [d.name for d in cur.description]
            rows = [list(r) for r in cur.fetchall()]
    conn.rollback()
    duration_ms = int((time.time() - t0) * 1000)
    return {
        "jobCode": payload.jobCode,
        "status": "SUCCESS",
        "toolCode": "sql_tool",
        "dataset": payload.dataset,
        "rule": payload.rule,
        "action": payload.action,
        "steps": [
            {"step": "sql_audit", "result": "PASS"},
            {"step": "execute_query", "result": "SUCCESS", "detail": {"rowCount": len(rows), "limit": limit}},
        ],
        "result": {"columns": cols, "rows": rows},
        "successRate": 100,
        "manualCorrectionRate": 0,
        "durationMs": duration_ms,
        "qualityImprovement": 10,
        "riskEvents": 0,
        "generatedAt": utc_now_iso(),
        "mode": "DB",
    }


def run_metadata_agent(conn: psycopg.Connection, payload: RuntimeRequest, schema: str) -> dict[str, Any]:
    table_name = payload.dataset
    t0 = time.time()
    with conn.cursor() as cur:
        cur.execute(
            """
            SELECT column_name, data_type, is_nullable
            FROM information_schema.columns
            WHERE table_schema = %s AND table_name = %s
            ORDER BY ordinal_position
            """,
            (schema, table_name),
        )
        columns = [{"name": r[0], "type": r[1], "nullable": r[2]} for r in cur.fetchall()]

        cur.execute(
            """
            SELECT tc.constraint_type, kcu.column_name
            FROM information_schema.table_constraints tc
            LEFT JOIN information_schema.key_column_usage kcu
              ON tc.constraint_name = kcu.constraint_name
             AND tc.table_schema = kcu.table_schema
             AND tc.table_name = kcu.table_name
            WHERE tc.table_schema = %s AND tc.table_name = %s
            ORDER BY tc.constraint_type, kcu.ordinal_position
            """,
            (schema, table_name),
        )
        constraints = [{"type": r[0], "column": r[1]} for r in cur.fetchall()]

        row_count = 0
        if columns:
            cur.execute(f'SELECT COUNT(*)::bigint FROM "{table_name}"')
            row_count = int(cur.fetchone()[0])
    conn.rollback()
    duration_ms = int((time.time() - t0) * 1000)
    exists = len(columns) > 0
    return {
        "jobCode": payload.jobCode,
        "status": "SUCCESS" if exists else "FAILED",
        "toolCode": "metadata_tool",
        "dataset": payload.dataset,
        "rule": payload.rule,
        "action": payload.action,
        "steps": [
            {"step": "discover_table", "result": "SUCCESS" if exists else "FAILED"},
            {"step": "extract_schema", "result": "SUCCESS" if exists else "FAILED", "detail": {"columns": len(columns)}},
        ],
        "metadata": {"schema": schema, "table": table_name, "rowCount": row_count, "columns": columns, "constraints": constraints},
        "successRate": 100 if exists else 0,
        "manualCorrectionRate": 0 if exists else 100,
        "durationMs": duration_ms,
        "qualityImprovement": 5 if exists else 0,
        "riskEvents": 0 if exists else 1,
        "generatedAt": utc_now_iso(),
        "mode": "DB",
    }


def table_column_exists(conn: psycopg.Connection, schema: str, table_name: str, column_name: str) -> bool:
    with conn.cursor() as cur:
        cur.execute(
            """
            SELECT 1
            FROM information_schema.columns
            WHERE table_schema = %s AND table_name = %s AND column_name = %s
            """,
            (schema, table_name, column_name),
        )
        return cur.fetchone() is not None


def quality_placeholder(token: str) -> str:
    return f"MASKED_{token}"



def run_data_quality_agent(conn: psycopg.Connection, payload: RuntimeRequest, schema: str) -> dict[str, Any]:
    table_name = payload.dataset
    target_column = payload.targetColumn or "mobile"
    t0 = time.time()

    if not table_column_exists(conn, schema, table_name, target_column):
        conn.rollback()
        duration_ms = int((time.time() - t0) * 1000)
        return {
            "jobCode": payload.jobCode,
            "status": "FAILED",
            "toolCode": "data_quality_tool",
            "dataset": payload.dataset,
            "rule": payload.rule,
            "action": payload.action,
            "steps": [
                {
                    "step": "validate_target",
                    "result": "FAILED",
                    "detail": {"schema": schema, "table": table_name, "column": target_column},
                }
            ],
            "successRate": 0,
            "manualCorrectionRate": 100,
            "durationMs": duration_ms,
            "qualityImprovement": 0,
            "riskEvents": 1,
            "generatedAt": utc_now_iso(),
            "mode": "DB",
        }

    with conn.cursor() as cur:
        cur.execute(f'SELECT COUNT(*)::bigint FROM "{table_name}"')
        total = int(cur.fetchone()[0])

        cur.execute(f'SELECT COUNT(*)::bigint FROM "{table_name}" WHERE "{target_column}" IS NULL')
        nulls_before = int(cur.fetchone()[0])

        steps: list[dict[str, Any]] = [
            {
                "step": "identify_issue",
                "result": "SUCCESS",
                "detail": {"table": table_name, "column": target_column, "total": total, "nulls": nulls_before},
            }
        ]

        updated = 0
        token_base = payload.rollbackTargetJobCode or payload.jobCode
        placeholder = quality_placeholder(token_base)
        if payload.action in ("repair", "fix"):
            cur.execute(
                f'UPDATE "{table_name}" SET "{target_column}" = %s WHERE "{target_column}" IS NULL',
                (placeholder,),
            )
            updated = cur.rowcount
            conn.commit()
            steps.append(
                {"step": "apply_fix", "result": "SUCCESS", "detail": {"updated": updated, "placeholder": placeholder}}
            )
        elif payload.action == "rollback":
            cur.execute(
                f'UPDATE "{table_name}" SET "{target_column}" = NULL WHERE "{target_column}" = %s',
                (placeholder,),
            )
            updated = cur.rowcount
            conn.commit()
            steps.append(
                {"step": "rollback_fix", "result": "SUCCESS", "detail": {"updated": updated, "placeholder": placeholder}}
            )
        else:
            conn.rollback()
            steps.append({"step": "apply_fix", "result": "SKIPPED"})

        with conn.cursor() as cur2:
            cur2.execute(f'SELECT COUNT(*)::bigint FROM "{table_name}" WHERE "{target_column}" IS NULL')
            nulls_after = int(cur2.fetchone()[0])
        conn.rollback()

    duration_ms = int((time.time() - t0) * 1000)
    improvement = 0
    if total > 0:
        improvement = int(((nulls_before - nulls_after) / total) * 100)
        if improvement < 0:
            improvement = 0

    status = "SUCCESS"
    return {
        "jobCode": payload.jobCode,
        "status": status,
        "toolCode": "data_quality_tool",
        "dataset": payload.dataset,
        "rule": payload.rule,
        "action": payload.action,
        "steps": steps,
        "metrics": {
            "total": total,
            "nullsBefore": nulls_before,
            "nullsAfter": nulls_after,
            "updated": updated,
            "placeholder": placeholder,
        },
        "successRate": 100 if status == "SUCCESS" else 0,
        "manualCorrectionRate": 0 if nulls_after == 0 else min(100, to_int((nulls_after * 100) / max(total, 1), 0)),
        "durationMs": duration_ms,
        "qualityImprovement": max(0, improvement),
        "riskEvents": 0,
        "generatedAt": utc_now_iso(),
        "mode": "DB",
    }


@app.get("/health")
def health() -> dict[str, Any]:
    cfg = db_config_from_env()
    return {
        "status": "UP",
        "service": "calm-ai-runtime",
        "time": utc_now_iso(),
        "dbEnabled": cfg is not None,
    }


@app.post("/runtime/execute")
def execute(payload: RuntimeRequest) -> dict[str, Any]:
    tool_code = payload.toolCode or "data_quality_tool"
    cfg = db_config_from_env()
    if cfg is None:
        return simulate(payload)

    try:
        with open_conn(cfg) as conn:
            if tool_code == "sql_tool":
                return run_sql_agent(conn, payload)
            if tool_code == "metadata_tool":
                return run_metadata_agent(conn, payload, cfg.schema)
            return run_data_quality_agent(conn, payload, cfg.schema)
    except Exception as exc:
        return {
            "jobCode": payload.jobCode,
            "status": "FAILED",
            "toolCode": tool_code,
            "dataset": payload.dataset,
            "rule": payload.rule,
            "action": payload.action,
            "steps": [{"step": "runtime_error", "result": "FAILED", "detail": {"type": exc.__class__.__name__}}],
            "successRate": 0,
            "manualCorrectionRate": 100,
            "durationMs": 1500,
            "qualityImprovement": 0,
            "riskEvents": 1,
            "generatedAt": utc_now_iso(),
            "mode": "DB",
        }
