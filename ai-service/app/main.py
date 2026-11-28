import logging
import os
from contextlib import asynccontextmanager
from pathlib import Path

import joblib
from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import JSONResponse

from app.api.v1 import catalog, drawings, jobs
from app.pipeline.catalog import InvalidCatalog
from app.pipeline.drawing_file import InvalidDrawing
from app.pipeline.jobs import JobManager
from core.inference import load_model

SERVICE_ROOT = Path(__file__).resolve().parent.parent
MODEL_PATH = Path(os.getenv("MODEL_PATH", SERVICE_ROOT / "models" / "v5"))
VIEW_MODEL_PATH = Path(os.getenv("VIEW_MODEL_PATH", SERVICE_ROOT / "models" / "v2" / "view_model.joblib"))
CORRECTIONS_PATH = os.getenv("CORRECTIONS_PATH", str(SERVICE_ROOT / "data" / "corrections.csv"))


logging.basicConfig(format="%(levelname)s:     %(name)s %(message)s")
logging.getLogger("ainnovaq.timing").setLevel(logging.INFO)
logging.getLogger("ainnovaq.jobs").setLevel(logging.INFO)


@asynccontextmanager
async def lifespan(app: FastAPI):
    app.state.model = load_model(MODEL_PATH)
    app.state.view_model = joblib.load(VIEW_MODEL_PATH)
    app.state.corrections_path = CORRECTIONS_PATH
    app.state.jobs = JobManager(MODEL_PATH, VIEW_MODEL_PATH, float(os.getenv("JOB_ABANDONED_AFTER_SECONDS", "60")))
    yield
    app.state.jobs.shutdown()


app = FastAPI(title="AINNOVAQ ai-service", version="1.0.0", lifespan=lifespan)
app.include_router(drawings.router)
app.include_router(jobs.router)
app.include_router(catalog.router)


@app.get("/health")
def health(request: Request):
    return {"status": "UP", "modelVersion": request.app.state.model.get("version", ""),
            "viewModelVersion": request.app.state.view_model.get("version", "")}


def problem(status: int, code: str, detail: str) -> JSONResponse:
    return JSONResponse({"type": "about:blank", "status": status, "detail": detail, "code": code},
                        status_code=status, media_type="application/problem+json")


@app.exception_handler(InvalidDrawing)
def invalid_drawing(_: Request, ex: InvalidDrawing):
    return problem(422, "INVALID_DXF", str(ex))


@app.exception_handler(InvalidCatalog)
def invalid_catalog(_: Request, ex: InvalidCatalog):
    return problem(422, "INVALID_PDF", str(ex))


@app.exception_handler(HTTPException)
def http_error(_: Request, ex: HTTPException):
    if isinstance(ex.detail, dict):
        return problem(ex.status_code, ex.detail["code"], ex.detail["detail"])
    return problem(ex.status_code, "HTTP_ERROR", str(ex.detail))
