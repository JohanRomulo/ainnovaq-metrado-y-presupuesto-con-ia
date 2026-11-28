import base64
import gzip
import json
import logging
import multiprocessing
import os
import shutil
import tempfile
import threading
import time
import uuid
from dataclasses import dataclass, field

import joblib
from fastapi.encoders import jsonable_encoder
from fastapi.responses import JSONResponse

from app.pipeline.analyze import analyze_document
from app.pipeline.drawing_file import UNIT_FACTORS, InvalidDrawing, copy_upload, read_document
from app.pipeline.inspect import inspect_document
from app.pipeline.render import presentation_layouts, render_layout, render_svg
from core.inference import load_model
from core.timing import Laps

log = logging.getLogger("ainnovaq.jobs")

RUNNING, DONE, FAILED = "RUNNING", "DONE", "FAILED"

PROCESSES = multiprocessing.get_context("spawn")


def packed(svg: str) -> str:
    return base64.b64encode(gzip.compress(svg.encode("utf-8"), 6)).decode("ascii")


def inspect_file(path, view_model, render):
    laps = Laps("inspect")
    doc = read_document(path)
    laps.mark("read_dxf")
    result = inspect_document(doc, view_model)
    laps.mark("inspect_document")
    if render:
        unit = result["detectedUnit"]
        svg = render_svg(doc, UNIT_FACTORS.get(unit))
        result["svg"] = packed(svg)
        result["svgUnit"] = unit
        laps.mark("render_model_space")
        result["layouts"] = [{"name": layout.dxf.name, "svg": packed(render_layout(doc, layout))}
                             for layout in presentation_layouts(doc)]
        laps.mark("render_layouts")
    return result


def analyze_file(path, model, view_model, factor, mappings, view_roles, disciplines, sheet_disciplines, layout,
                 only_kept_views):
    laps = Laps("analyze")
    doc = read_document(path)
    laps.mark("read_dxf")
    return analyze_document(doc, model, factor, mappings, view_model, view_roles, disciplines, sheet_disciplines,
                            layout, only_kept_views)


def run_job(kind, folder, params, model_path, view_model_path):
    logging.basicConfig(format="%(levelname)s:     %(name)s %(message)s")
    logging.getLogger("ainnovaq.timing").setLevel(logging.INFO)
    upload = os.path.join(folder, "upload.dxf")
    try:
        view_model = joblib.load(view_model_path)
        if kind == "inspect":
            result = inspect_file(upload, view_model, params["render"])
        else:
            result = analyze_file(upload, load_model(model_path), view_model, **params)
        body = JSONResponse(jsonable_encoder(result)).body
        write_atomically(os.path.join(folder, "result.json"), body)
    except InvalidDrawing as ex:
        write_error(folder, "INVALID_DXF", str(ex))
    except Exception as ex:
        log.exception("Job failed")
        write_error(folder, "JOB_FAILED", str(ex))


def write_error(folder, code, detail):
    write_atomically(os.path.join(folder, "error.json"), json.dumps({"code": code, "detail": detail}).encode("utf-8"))


def write_atomically(path, content):
    with open(path + ".tmp", "wb") as out:
        out.write(content)
    os.replace(path + ".tmp", path)


class JobsBusy(Exception):
    pass


@dataclass
class Job:
    id: str
    kind: str
    folder: str
    started: float = field(default_factory=time.monotonic)
    last_seen: float = field(default_factory=time.monotonic)
    process: object = None
    status: str = RUNNING
    error: dict | None = None
    seconds: float | None = None


class JobManager:

    def __init__(self, model_path, view_model_path, abandoned_after=60.0, watch_every=5.0, target=run_job):
        self.model_path, self.view_model_path = str(model_path), str(view_model_path)
        self.abandoned_after, self.watch_every, self.target = abandoned_after, watch_every, target
        self.jobs = {}
        self.lock = threading.RLock()
        self.stopped = threading.Event()
        self.watcher = threading.Thread(target=self._watch, name="jobs-watcher", daemon=True)
        self.watcher.start()

    def start(self, kind, stream, params):
        with self.lock:
            if any(self._refresh(job).status == RUNNING for job in self.jobs.values()):
                raise JobsBusy()
            job = Job(uuid.uuid4().hex, kind, tempfile.mkdtemp(prefix="ainnovaq-job-"))
            self.jobs[job.id] = job
        try:
            copy_upload(stream, os.path.join(job.folder, "upload.dxf"))
            process = PROCESSES.Process(target=self.target, name=f"job-{job.id}", daemon=True,
                                        args=(kind, job.folder, params, self.model_path, self.view_model_path))
            with self.lock:
                process.start()
                job.process = process
        except InvalidDrawing as ex:
            self._end(job, FAILED, {"code": "INVALID_DXF", "detail": str(ex)})
        except Exception:
            self._forget(job)
            raise
        log.info("Job %s (%s) started", job.id, kind)
        return job.id

    def status(self, job_id):
        with self.lock:
            job = self.jobs.get(job_id)
            if job is None:
                return None
            job.last_seen = time.monotonic()
            return self._refresh(job)

    def result_path(self, job_id):
        job = self.status(job_id)
        return os.path.join(job.folder, "result.json") if job is not None and job.status == DONE else None

    def cancel(self, job_id):
        with self.lock:
            job = self.jobs.get(job_id)
            if job is None:
                return False
            self._kill(job)
            self._forget(job)
        log.info("Job %s cancelled", job_id)
        return True

    def forget(self, job_id):
        with self.lock:
            job = self.jobs.get(job_id)
            if job is not None:
                self._forget(job)

    def shutdown(self):
        self.stopped.set()
        with self.lock:
            for job in list(self.jobs.values()):
                self._kill(job)
                self._forget(job)

    def _refresh(self, job):
        if job.status == RUNNING and job.process is not None and not job.process.is_alive():
            job.process.join()
            error = os.path.join(job.folder, "error.json")
            if os.path.exists(os.path.join(job.folder, "result.json")):
                self._end(job, DONE)
            elif os.path.exists(error):
                with open(error, encoding="utf-8") as f:
                    self._end(job, FAILED, json.load(f))
            else:
                self._end(job, FAILED, {"code": "JOB_KILLED", "detail": f"Exit code {job.process.exitcode}"})
        return job

    def _end(self, job, status, error=None):
        job.status, job.error = status, error
        job.seconds = round(time.monotonic() - job.started, 1)
        log.info("Job %s %s in %.1fs", job.id, status, job.seconds)

    def _kill(self, job):
        process = job.process
        if process is not None and process.is_alive():
            process.terminate()
            process.join(5)
            if process.is_alive():
                process.kill()
                process.join(5)

    def _forget(self, job):
        self.jobs.pop(job.id, None)
        shutil.rmtree(job.folder, ignore_errors=True)

    def _watch(self):
        while not self.stopped.wait(self.watch_every):
            now = time.monotonic()
            with self.lock:
                for job in list(self.jobs.values()):
                    if now - job.last_seen > self.abandoned_after:
                        log.warning("Job %s abandoned: nobody asked for %.0fs", job.id, now - job.last_seen)
                        self._kill(job)
                        self._forget(job)
