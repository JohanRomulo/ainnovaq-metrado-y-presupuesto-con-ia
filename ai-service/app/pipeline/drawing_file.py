import gzip
import os
import shutil
import tempfile
from contextlib import contextmanager
from typing import BinaryIO, Iterator

import ezdxf
from ezdxf import recover

GZIP_MAGIC = b"\x1f\x8b"

INSUNITS = {1: ("in", 0.0254), 2: ("ft", 0.3048), 4: ("mm", 0.001), 5: ("cm", 0.01), 6: ("m", 1.0), 14: ("dm", 0.1)}
UNIT_FACTORS = {code: factor for code, factor in INSUNITS.values()}


class InvalidDrawing(Exception):
    pass


def copy_upload(stream: BinaryIO, path: str) -> None:
    head = stream.read(2)
    stream.seek(0)
    with open(path, "wb") as out:
        if head == GZIP_MAGIC:
            try:
                with gzip.GzipFile(fileobj=stream, mode="rb") as gz:
                    shutil.copyfileobj(gz, out, length=1024 * 1024)
            except OSError as ex:
                raise InvalidDrawing("The compressed file is damaged") from ex
        else:
            shutil.copyfileobj(stream, out, length=1024 * 1024)


@contextmanager
def stored_upload(stream: BinaryIO) -> Iterator[str]:
    fd, path = tempfile.mkstemp(suffix=".dxf")
    os.close(fd)
    try:
        copy_upload(stream, path)
        yield path
    finally:
        os.remove(path)


def read_document(path: str):
    try:
        doc = ezdxf.readfile(path)
        doc.audit()
        return doc
    except IOError as ex:
        raise InvalidDrawing("The file is not a valid DXF drawing") from ex
    except Exception:
        pass
    try:
        doc, _auditor = recover.readfile(path)
    except (IOError, ezdxf.DXFStructureError) as ex:
        raise InvalidDrawing("The file is not a valid DXF drawing") from ex
    return doc


def unit_code(factor: float) -> str | None:
    for code, value in UNIT_FACTORS.items():
        if abs(value - factor) < 1e-12:
            return code
    return None
