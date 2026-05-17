"""APK helpers: list entries, extract DEX/SO bytes, compute SHA-256."""

from __future__ import annotations

import hashlib
import os
import zipfile
from typing import Iterator, Tuple


def sha256_of_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def file_size(path: str) -> int:
    return os.path.getsize(path)


def open_apk(path: str) -> zipfile.ZipFile:
    return zipfile.ZipFile(path, "r")


def list_dex_entries(zf: zipfile.ZipFile) -> list:
    """Return entry names matching classes*.dex at the APK root."""
    return sorted(
        n for n in zf.namelist()
        if "/" not in n and n.startswith("classes") and n.endswith(".dex")
    )


def list_so_entries(zf: zipfile.ZipFile) -> list:
    """Return entry names of native libraries: lib/<abi>/*.so."""
    out = []
    for n in zf.namelist():
        if n.startswith("lib/") and n.endswith(".so"):
            parts = n.split("/")
            if len(parts) == 3:
                out.append(n)
    return sorted(out)


def read_dex_entries(zf: zipfile.ZipFile) -> dict:
    return {name: zf.read(name) for name in list_dex_entries(zf)}


def read_so_entries(zf: zipfile.ZipFile) -> dict:
    return {name: zf.read(name) for name in list_so_entries(zf)}


def has_entry(zf: zipfile.ZipFile, name: str) -> bool:
    try:
        zf.getinfo(name)
        return True
    except KeyError:
        return False


def extract_to(zf: zipfile.ZipFile, dest_dir: str) -> str:
    os.makedirs(dest_dir, exist_ok=True)
    zf.extractall(dest_dir)
    return dest_dir


def safe_read(zf: zipfile.ZipFile, name: str) -> bytes:
    try:
        return zf.read(name)
    except KeyError:
        return b""


def iter_entries(zf: zipfile.ZipFile) -> Iterator[Tuple[str, int]]:
    for info in zf.infolist():
        yield info.filename, info.file_size
