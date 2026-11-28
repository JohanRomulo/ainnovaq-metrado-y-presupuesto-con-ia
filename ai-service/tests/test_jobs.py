import io
import os
import signal
import time
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.pipeline.jobs import DONE, FAILED, RUNNING, JobManager, JobsBusy

SAMPLE = Path(__file__).resolve().parent / "data" / "plano_prueba.dxf"


def sleeper(kind, folder, params, model_path, view_model_path):
    time.sleep(120)


def quick(kind, folder, params, model_path, view_model_path):
    with open(os.path.join(folder, "result.json"), "w") as f:
        f.write('{"ok": true}')


def alive(pid):
    try:
        with open(f"/proc/{pid}/stat") as f:
            return f.read().split(")")[-1].split()[0] != "Z"
    except OSError:
        return False


def wait_until(condition, seconds=20):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        if condition():
            return True
        time.sleep(0.1)
    return False


def manager(target=sleeper, abandoned_after=60.0):
    return JobManager("model", "view", abandoned_after=abandoned_after, watch_every=0.2, target=target)


def started(jobs):
    job_id = jobs.start("analyze", io.BytesIO(b"0\nEOF\n"), {})
    return job_id, jobs.jobs[job_id]


@pytest.fixture
def jobs():
    m = manager()
    yield m
    m.shutdown()


def test_one_job_at_a_time(jobs):
    started(jobs)
    with pytest.raises(JobsBusy):
        jobs.start("analyze", io.BytesIO(b"0\nEOF\n"), {})


def test_cancel_kills_the_process_and_removes_its_files(jobs):
    job_id, job = started(jobs)
    pid, folder = job.process.pid, job.folder
    assert alive(pid) and os.path.isdir(folder)

    assert jobs.cancel(job_id)

    assert not alive(pid)
    assert not os.path.exists(folder)
    assert jobs.status(job_id) is None
    assert not jobs.cancel(job_id)


def test_a_new_job_can_start_right_after_a_cancel(jobs):
    job_id, _ = started(jobs)
    jobs.cancel(job_id)
    started(jobs)


def test_a_job_nobody_asks_about_is_killed_and_forgotten():
    jobs = manager(abandoned_after=1.0)
    try:
        job_id, job = started(jobs)
        pid, folder = job.process.pid, job.folder
        assert wait_until(lambda: job_id not in jobs.jobs)
        assert not alive(pid)
        assert not os.path.exists(folder)
        started(jobs)
    finally:
        jobs.shutdown()


def test_asking_keeps_the_job_going():
    jobs = manager(abandoned_after=1.0)
    try:
        job_id, job = started(jobs)
        deadline = time.monotonic() + 2.5
        while time.monotonic() < deadline:
            assert jobs.status(job_id).status == RUNNING
            time.sleep(0.2)
        assert alive(job.process.pid)
    finally:
        jobs.shutdown()


def test_a_process_killed_from_outside_fails_the_job(jobs):
    job_id, job = started(jobs)
    os.kill(job.process.pid, signal.SIGKILL)

    assert wait_until(lambda: jobs.status(job_id).status == FAILED)
    assert jobs.status(job_id).error["code"] == "JOB_KILLED"
    started(jobs)


def test_a_finished_job_leaves_its_result():
    jobs = manager(target=quick)
    try:
        job_id, _ = started(jobs)
        assert wait_until(lambda: jobs.status(job_id).status == DONE)
        with open(jobs.result_path(job_id)) as f:
            assert f.read() == '{"ok": true}'
        assert jobs.status(job_id).seconds is not None
    finally:
        jobs.shutdown()


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as c:
        yield c


def follow(client, job_id):
    def done():
        return client.get(f"/v1/jobs/{job_id}").json()["status"] != RUNNING

    assert wait_until(done, 180)
    return client.get(f"/v1/jobs/{job_id}").json()


def upload(data=None):
    return {"file": ("plano.dxf", data if data is not None else SAMPLE.read_bytes(), "application/octet-stream")}


def test_the_analyze_job_gives_what_the_direct_call_gives(client):
    direct = client.post("/v1/drawings/analyze", files=upload(), data={"unit": "m"}).json()

    response = client.post("/v1/jobs/analyze", files=upload(), data={"unit": "m"})
    assert response.status_code == 202
    job_id = response.json()["jobId"]
    assert follow(client, job_id)["status"] == DONE

    result = client.get(f"/v1/jobs/{job_id}/result")
    assert result.status_code == 200
    body = result.json()
    direct.pop("seconds"), body.pop("seconds")
    assert body == direct
    assert client.get(f"/v1/jobs/{job_id}/result").status_code == 404
    assert client.get(f"/v1/jobs/{job_id}").status_code == 404


def test_the_inspect_job_gives_the_drawing_when_asked(client):
    job_id = client.post("/v1/jobs/inspect", files=upload(), data={"render": "true"}).json()["jobId"]
    assert follow(client, job_id)["status"] == DONE
    body = client.get(f"/v1/jobs/{job_id}/result").json()
    assert body["entityCount"] > 0 and body["svg"]


def test_an_unreadable_file_fails_the_job_with_its_code(client):
    job_id = client.post("/v1/jobs/inspect", files=upload(b"this is not a drawing")).json()["jobId"]
    job = follow(client, job_id)
    assert job["status"] == FAILED
    assert job["error"]["code"] == "INVALID_DXF"
    assert client.get(f"/v1/jobs/{job_id}/result").status_code == 404
    client.delete(f"/v1/jobs/{job_id}")


def test_a_second_job_is_refused_while_one_runs(client):
    job_id = client.post("/v1/jobs/inspect", files=upload()).json()["jobId"]
    second = client.post("/v1/jobs/analyze", files=upload())
    assert second.status_code == 409
    assert second.json()["code"] == "JOB_RUNNING"
    assert client.delete(f"/v1/jobs/{job_id}").status_code == 204
    assert client.delete(f"/v1/jobs/{job_id}").status_code == 404
    assert client.get(f"/v1/jobs/{job_id}").status_code == 404


def test_invalid_fields_are_refused_before_starting(client):
    response = client.post("/v1/jobs/analyze", files=upload(), data={"unit": "km"})
    assert response.status_code == 422
    assert response.json()["code"] == "INVALID_UNIT"
