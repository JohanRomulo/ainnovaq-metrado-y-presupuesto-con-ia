from typing import Annotated

from fastapi import APIRouter, BackgroundTasks, Form, HTTPException, Request, Response
from fastapi.responses import FileResponse

from app.api.v1.drawings import (DrawingFile, UnitField, parse_layout, parse_mappings, parse_string_list,
                                 parse_view_roles, unit_factor)
from app.pipeline.jobs import JobsBusy

router = APIRouter(prefix="/v1/jobs", tags=["jobs"])


def start(request, kind, file, params):
    try:
        return {"jobId": request.app.state.jobs.start(kind, file.file, params)}
    except JobsBusy:
        raise HTTPException(409, detail={"code": "JOB_RUNNING", "detail": "Another drawing is being read"})


@router.post("/inspect", status_code=202)
def inspect(request: Request, file: DrawingFile, render: Annotated[bool, Form()] = False):
    return start(request, "inspect", file, {"render": render})


@router.post("/analyze", status_code=202)
def analyze(request: Request, file: DrawingFile, unit: UnitField = None, mappings: Annotated[str | None, Form()] = None,
            views: Annotated[str | None, Form()] = None, disciplines: Annotated[str | None, Form()] = None,
            sheets: Annotated[str | None, Form()] = None, layout: Annotated[str | None, Form()] = None,
            onlyKeptViews: Annotated[bool, Form()] = False):
    return start(request, "analyze", file, {
        "factor": unit_factor(unit), "mappings": parse_mappings(mappings), "view_roles": parse_view_roles(views),
        "disciplines": parse_string_list(disciplines, "INVALID_DISCIPLINES", "disciplines"),
        "sheet_disciplines": parse_string_list(sheets, "INVALID_SHEETS", "sheets"),
        "layout": parse_layout(layout), "only_kept_views": onlyKeptViews})


def not_found():
    return HTTPException(404, detail={"code": "JOB_NOT_FOUND", "detail": "No such job: it was abandoned or the service "
                                                                         "restarted"})


@router.get("/{job_id}")
def status(request: Request, job_id: str):
    job = request.app.state.jobs.status(job_id)
    if job is None:
        raise not_found()
    return {"jobId": job.id, "status": job.status, "error": job.error, "seconds": job.seconds}


@router.get("/{job_id}/result")
def result(request: Request, job_id: str, tasks: BackgroundTasks):
    jobs = request.app.state.jobs
    path = jobs.result_path(job_id)
    if path is None:
        raise not_found()
    tasks.add_task(jobs.forget, job_id)
    return FileResponse(path, media_type="application/json")


@router.delete("/{job_id}", status_code=204)
def cancel(request: Request, job_id: str):
    if not request.app.state.jobs.cancel(job_id):
        raise not_found()
    return Response(status_code=204)
