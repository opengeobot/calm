# Infra (Docker Verification)

## Start Profiles

- Core dependencies only:
  - `docker compose -f infra/docker-compose.yml --profile core up -d`
- Core + app runtime:
  - `docker compose -f infra/docker-compose.yml --profile app up -d --build`
- Full stack:
  - `docker compose -f infra/docker-compose.yml --profile full up -d --build`

## Verification Flow

1. Start `full` profile
2. Run init script:
   - `powershell -ExecutionPolicy Bypass -File infra/scripts/init.ps1`
3. Run verify script:
   - `powershell -ExecutionPolicy Bypass -File infra/scripts/verify.ps1`

