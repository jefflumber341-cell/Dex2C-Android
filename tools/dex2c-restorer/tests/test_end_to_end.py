"""End-to-end test: build a tiny synthetic APK, run the CLI, check outputs.

The APK has:
  - a hand-crafted minimal DEX with one user class and one native method
  - a minimal ELF64 .so exporting the matching JNI short symbol

We don't pretend the DEX is realistic; we generate just enough bytes to make
the parser happy.
"""

from __future__ import annotations

import json
import os
import struct
import zipfile
from pathlib import Path

import pytest

from tests.test_elf_stdlib import _build_minimal_elf64
from dex2c_restorer import cli


# ---------------------------------------------------------------------------
# Synthetic DEX construction
# ---------------------------------------------------------------------------

def _uleb128(value: int) -> bytes:
    out = bytearray()
    while True:
        b = value & 0x7F
        value >>= 7
        if value:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def _build_minimal_dex(class_descriptor: str, method_name: str) -> bytes:
    """Produce a DEX with: 1 string-pool entry per used string, 1 type, 1 proto,
    1 method id, 1 class def with a single direct native method.

    Layout (in order):
      [header 0x70]
      [string_ids]            string_count * u4
      [type_ids]              type_count   * u4
      [proto_ids]             proto_count  * 12
      [method_ids]            method_count * 8
      [class_defs]            class_count  * 32
      [string_data items]
      [type_list]             (empty params)
      [class_data]
    """
    # Strings we need:
    #   0: shorty   "V"
    #   1: type     "V"
    #   2: type     class_descriptor (e.g. "Lcom/example/Foo;")
    #   3: method name
    strings_text = ["V", "V", class_descriptor, method_name]
    # Note: "V" appears twice intentionally (once as shorty, once as type
    # descriptor) — they live in the same string pool so we de-dupe in real
    # files, but here we keep them separate for layout simplicity.
    strings = strings_text

    # Types (each is a string_idx into the pool):
    #   type 0 -> "V" (string 1)
    #   type 1 -> class_descriptor (string 2)
    type_string_indices = [1, 2]

    # Protos: shorty="V" (str 0), return_type=type 0, no params.
    # Methods: class_idx=1, proto_idx=0, name_idx=3.
    HDR_SIZE = 0x70
    string_ids_off = HDR_SIZE
    type_ids_off = string_ids_off + 4 * len(strings)
    proto_ids_off = type_ids_off + 4 * len(type_string_indices)
    method_ids_off = proto_ids_off + 12 * 1
    class_defs_off = method_ids_off + 8 * 1
    data_start = class_defs_off + 32 * 1

    # Pre-build the data section, computing offsets as we go.
    data_blob = bytearray()
    string_data_offs = []
    for s in strings:
        string_data_offs.append(data_start + len(data_blob))
        utf8 = s.encode("utf-8")
        data_blob += _uleb128(len(s))   # utf16 length (close enough for ASCII)
        data_blob += utf8 + b"\x00"

    # class_data_item: (s,i,d,v fields) + 1 direct method (native).
    # ACC_NATIVE = 0x100, ACC_PUBLIC = 0x1, so access_flags = 0x101.
    class_data_off = data_start + len(data_blob)
    class_data = bytearray()
    class_data += _uleb128(0)      # static_fields_size
    class_data += _uleb128(0)      # instance_fields_size
    class_data += _uleb128(1)      # direct_methods_size
    class_data += _uleb128(0)      # virtual_methods_size
    class_data += _uleb128(0)      # method_idx_diff (first direct method)
    class_data += _uleb128(0x101)  # access_flags
    class_data += _uleb128(0)      # code_off (none — native methods have no code)
    data_blob += class_data

    file_size = data_start + len(data_blob)

    # ----- Pieces -----
    # Header
    magic = b"dex\n035\x00"
    header = bytearray(0x70)
    header[0:8] = magic
    # checksum (skip — we'll write 0; parser doesn't verify)
    # signature[20] (skip — zeros)
    struct.pack_into("<I", header, 0x20, file_size)
    struct.pack_into("<I", header, 0x24, 0x70)        # header_size
    struct.pack_into("<I", header, 0x28, 0x12345678)  # endian_tag
    struct.pack_into("<I", header, 0x2C, 0)           # link_size
    struct.pack_into("<I", header, 0x30, 0)           # link_off
    struct.pack_into("<I", header, 0x34, 0)           # map_off
    struct.pack_into("<I", header, 0x38, len(strings))            # string_ids_size
    struct.pack_into("<I", header, 0x3C, string_ids_off)
    struct.pack_into("<I", header, 0x40, len(type_string_indices))
    struct.pack_into("<I", header, 0x44, type_ids_off)
    struct.pack_into("<I", header, 0x48, 1)            # proto_ids_size
    struct.pack_into("<I", header, 0x4C, proto_ids_off)
    struct.pack_into("<I", header, 0x50, 0)            # field_ids_size
    struct.pack_into("<I", header, 0x54, 0)            # field_ids_off
    struct.pack_into("<I", header, 0x58, 1)            # method_ids_size
    struct.pack_into("<I", header, 0x5C, method_ids_off)
    struct.pack_into("<I", header, 0x60, 1)            # class_defs_size
    struct.pack_into("<I", header, 0x64, class_defs_off)
    struct.pack_into("<I", header, 0x68, 0)            # data_size
    struct.pack_into("<I", header, 0x6C, 0)            # data_off

    # string_ids
    sid_blob = b"".join(struct.pack("<I", off) for off in string_data_offs)
    # type_ids
    tid_blob = b"".join(struct.pack("<I", idx) for idx in type_string_indices)
    # proto_ids: shorty_idx=0, return_type_idx=0, parameters_off=0
    pid_blob = struct.pack("<III", 0, 0, 0)
    # method_ids: class_idx=1 (the user class), proto_idx=0, name_idx=3
    mid_blob = struct.pack("<HHI", 1, 0, 3)
    # class_defs: class_idx=1, access_flags=0x1, ..., class_data_off
    cdef_blob = struct.pack(
        "<IIIIIIII",
        1,   # class_idx
        1,   # access_flags
        0,   # superclass_idx (we'll just use 0; a real DEX would point at java/lang/Object)
        0,   # interfaces_off
        0xFFFFFFFF,  # source_file_idx (NO_INDEX)
        0,   # annotations_off
        class_data_off,
        0,   # static_values_off
    )

    return bytes(header) + sid_blob + tid_blob + pid_blob + mid_blob + cdef_blob + bytes(data_blob)


# ---------------------------------------------------------------------------
# Synthetic APK
# ---------------------------------------------------------------------------

def _build_apk(tmp_path: Path) -> Path:
    apk = tmp_path / "synthetic.apk"
    dex = _build_minimal_dex("Lcom/example/Foo;", "go")
    so = _build_minimal_elf64("Java_com_example_Foo_go")
    # Crude AndroidManifest.xml: not real binary AXML — the manifest parser
    # tolerates that and falls back to a UTF-16 scan.
    fake_manifest = (
        "amimo.dcc.DccApplication\x00"
        .encode("utf-16-le")
    )
    with zipfile.ZipFile(apk, "w") as zf:
        zf.writestr("classes.dex", dex)
        zf.writestr("lib/arm64-v8a/libnc.so", so)
        zf.writestr("AndroidManifest.xml", fake_manifest)
    return apk


# ---------------------------------------------------------------------------
# The actual test
# ---------------------------------------------------------------------------

def test_full_pipeline_scan(tmp_path, capsys):
    apk = _build_apk(tmp_path)
    rc = cli.main(["scan", str(apk), "--quiet"])
    assert rc == 0


def test_full_pipeline_restore(tmp_path):
    apk = _build_apk(tmp_path)
    out_dir = tmp_path / "out"
    rc = cli.main(["restore", str(apk), "-o", str(out_dir), "--quiet"])
    assert rc == 0

    # Required artifacts.
    assert (out_dir / "report.json").is_file()
    assert (out_dir / "report.md").is_file()
    assert (out_dir / "mapping.json").is_file()
    assert (out_dir / "patches" / "smali_patches.json").is_file()
    assert (out_dir / "patches" / "apply_patches.py").is_file()
    assert (out_dir / "patches" / "apply_restoration.sh").is_file()

    report = json.loads((out_dir / "report.json").read_text())
    assert report["detection"]["is_dex2c"] is True
    assert report["native_methods_total"] == 1

    patches = json.loads((out_dir / "patches" / "smali_patches.json").read_text())
    assert any(p["method_name"] == "go" for p in patches)
    assert any(p["match_kind"] == "short" for p in patches)
