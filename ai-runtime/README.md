# AI Runtime

FastAPI 服务，提供最小化运行时执行接口。

## Endpoints

- `GET /health`
- `POST /runtime/execute`

## Local Run

```bash
pip install -r requirements.txt
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

