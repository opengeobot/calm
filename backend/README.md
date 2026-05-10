# Backend (Spring Boot)

## Run Local

```bash
mvn spring-boot:run
```

## Core APIs

- `GET /api/v1/health`
- `GET/POST /api/v1/dictionary/{dictType}`
- `GET/POST /api/v1/configs`
- `GET/POST /api/v1/packs`
- `POST /api/v1/packs/{packCode}/{version}/publish`
- `POST /api/v1/packs/{packCode}/{version}/rollback`
- `GET/POST /api/v1/opc/jobs`
- `POST /api/v1/opc/jobs/{jobCode}/approve`
- `POST /api/v1/opc/jobs/{jobCode}/run`
- `POST /api/v1/opc/jobs/{jobCode}/replay`
- `GET /api/v1/opc/jobs/{jobCode}/approvals`
- `GET /api/v1/opc/jobs/{jobCode}/evidence`
- `GET /api/v1/opc/jobs/{jobCode}/evaluation`
- `GET /api/v1/opc/jobs/{jobCode}/replays`
- `GET/POST /api/v1/tools`
- `GET /api/v1/market/items`
- `GET /api/v1/market/items/{itemCode}`
- `GET /api/v1/market/items/{itemCode}/releases`
- `POST /api/v1/market/items/{itemCode}/releases`
- `POST /api/v1/market/install`
- `POST /api/v1/market/uninstall`
- `POST /api/v1/market/rollback`
- `GET /api/v1/market/installs`
- `GET /api/v1/memory/search`
- `POST /api/v1/memory`
- `GET/POST /api/v1/evaluation/rules`
- `GET /api/v1/distillation/suggestions`
- `POST /api/v1/distillation/suggestions/{suggestionId}/adopt`
- `GET/POST /api/v1/ontology/types`
- `GET/POST /api/v1/ontology/entities`
- `GET/POST /api/v1/graph/relations`
- `GET /api/v1/graph/neighbors/{entityCode}`
- `GET /api/v1/graph/recall`
- `GET /api/v1/graph/impact/{entityCode}`
- `GET /api/v1/phase3/routing/recommend`
- `GET /api/v1/phase3/recommendations/reuse`
- `POST /api/v1/phase3/review/monthly`
- `GET /api/v1/phase3/review/reports`
- `GET /api/v1/audit`
- `GET /api/v1/phase2/dashboard`
- `GET /api/v1/stages/readiness`
- `GET/POST /api/v1/phase2/actions`
- `POST /api/v1/phase2/actions/{actionCode}/status`
- `GET /api/v1/phase3/dashboard`
- `GET /api/v1/phase3/readiness`
- `GET/POST /api/v1/phase3/actions`
- `POST /api/v1/phase3/actions/{actionCode}/status`

## Unified Baseline

- 统一日志：`TraceLoggingFilter`
- 统一国际化：`i18n/messages_zh.properties` + `i18n/messages_en.properties`
- 统一数据字典：`dictionary_entries`
- 统一系统配置：`system_configs`
