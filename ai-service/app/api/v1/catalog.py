import os
import shutil
import tempfile
from typing import Annotated

from fastapi import APIRouter, File, UploadFile

from app.pipeline.catalog import extract_catalog

router = APIRouter(prefix="/v1/catalog", tags=["catalog"])


@router.post("/extract")
def extract(file: Annotated[UploadFile, File(description="PDF supplement of the Costos catalog")]):
    fd, path = tempfile.mkstemp(suffix=".pdf")
    try:
        with os.fdopen(fd, "wb") as out:
            shutil.copyfileobj(file.file, out, length=1024 * 1024)
        return extract_catalog(path)
    finally:
        os.remove(path)
