"""Minimal DEX file parser.

Goal: enumerate all methods in a DEX, with their access flags. We do not
attempt to decode bytecode; we only need enough to know which methods exist
and which carry ACC_NATIVE.

Reference: https://source.android.com/docs/core/runtime/dex-format

Layout we touch:
    - header_item            (offset 0)
    - string_id_item[]
    - type_id_item[]
    - proto_id_item[]
    - field_id_item[]
    - method_id_item[]
    - class_def_item[]       (each may point at a class_data_item)
    - class_data_item        (ULEB128-encoded list of methods)

Endianness: little-endian (we reject if the magic indicates otherwise).
"""

from __future__ import annotations

import struct
from dataclasses import dataclass
from typing import Iterator, List, Optional

from .models import JavaMethod


# ---------------------------------------------------------------------------
# Primitive readers
# ---------------------------------------------------------------------------

def read_uleb128(buf: bytes, off: int):
    """Return (value, new_offset)."""
    result = 0
    shift = 0
    pos = off
    while True:
        if pos >= len(buf):
            raise ValueError("truncated uleb128")
        b = buf[pos]
        pos += 1
        result |= (b & 0x7F) << shift
        if (b & 0x80) == 0:
            break
        shift += 7
        if shift > 35:
            raise ValueError("uleb128 too long")
    return result, pos


def read_sleb128(buf: bytes, off: int):
    result = 0
    shift = 0
    pos = off
    while True:
        if pos >= len(buf):
            raise ValueError("truncated sleb128")
        b = buf[pos]
        pos += 1
        result |= (b & 0x7F) << shift
        shift += 7
        if (b & 0x80) == 0:
            if shift < 32 and (b & 0x40):
                result |= -(1 << shift)
            break
        if shift > 35:
            raise ValueError("sleb128 too long")
    return result, pos


# ---------------------------------------------------------------------------
# DEX header
# ---------------------------------------------------------------------------

@dataclass
class DexHeader:
    magic: bytes
    checksum: int
    file_size: int
    header_size: int
    endian_tag: int
    string_ids_size: int
    string_ids_off: int
    type_ids_size: int
    type_ids_off: int
    proto_ids_size: int
    proto_ids_off: int
    method_ids_size: int
    method_ids_off: int
    class_defs_size: int
    class_defs_off: int


# 8s + I + 20s + 20 * I covers the full 0x70 DEX header.
# Layout (each `I` after `20s`):
#   1 file_size             11 proto_ids_size
#   2 header_size           12 proto_ids_off
#   3 endian_tag            13 field_ids_size
#   4 link_size             14 field_ids_off
#   5 link_off              15 method_ids_size
#   6 map_off               16 method_ids_off
#   7 string_ids_size       17 class_defs_size
#   8 string_ids_off        18 class_defs_off
#   9 type_ids_size         19 data_size
#  10 type_ids_off          20 data_off
_HEADER_FMT = "<8sI20s" + "I" * 20


def parse_header(buf: bytes) -> DexHeader:
    if len(buf) < 0x70:
        raise ValueError("file too small for DEX header")
    if not buf[:3] == b"dex" or buf[3] != ord("\n"):
        raise ValueError("not a DEX file (bad magic)")
    fields = struct.unpack_from(_HEADER_FMT, buf, 0)
    (
        magic, checksum, _signature,
        file_size, header_size, endian_tag,
        _link_size, _link_off, _map_off,
        string_ids_size, string_ids_off,
        type_ids_size, type_ids_off,
        proto_ids_size, proto_ids_off,
        _field_ids_size, _field_ids_off,
        method_ids_size, method_ids_off,
        class_defs_size, class_defs_off,
        _data_size, _data_off,
    ) = fields
    if endian_tag != 0x12345678:
        raise ValueError(f"unsupported endianness 0x{endian_tag:08x}")
    return DexHeader(
        magic=magic, checksum=checksum, file_size=file_size,
        header_size=header_size, endian_tag=endian_tag,
        string_ids_size=string_ids_size, string_ids_off=string_ids_off,
        type_ids_size=type_ids_size, type_ids_off=type_ids_off,
        proto_ids_size=proto_ids_size, proto_ids_off=proto_ids_off,
        method_ids_size=method_ids_size, method_ids_off=method_ids_off,
        class_defs_size=class_defs_size, class_defs_off=class_defs_off,
    )


# ---------------------------------------------------------------------------
# Strings, types, protos, methods
# ---------------------------------------------------------------------------

def _read_string(buf: bytes, string_data_off: int) -> str:
    # Skip the ULEB128 utf16_size and read the MUTF-8 bytes until NUL.
    _utf16_size, pos = read_uleb128(buf, string_data_off)
    end = buf.find(b"\x00", pos)
    if end < 0:
        raise ValueError("unterminated DEX string")
    raw = buf[pos:end]
    # MUTF-8 differs from UTF-8 only for U+0000 (encoded as 0xC0 0x80) and
    # for code points > U+FFFF (encoded as a surrogate pair). For our use
    # (class names, method names, type descriptors), plain UTF-8 decoding
    # works in 99.9% of cases; we fall back to a tolerant decode otherwise.
    try:
        return raw.decode("utf-8")
    except UnicodeDecodeError:
        return raw.decode("utf-8", errors="replace")


def _all_strings(buf: bytes, header: DexHeader) -> List[str]:
    out = [None] * header.string_ids_size
    for i in range(header.string_ids_size):
        off = header.string_ids_off + i * 4
        (string_data_off,) = struct.unpack_from("<I", buf, off)
        out[i] = _read_string(buf, string_data_off)
    return out


def _all_type_descriptors(buf: bytes, header: DexHeader, strings: List[str]) -> List[str]:
    out = [None] * header.type_ids_size
    for i in range(header.type_ids_size):
        off = header.type_ids_off + i * 4
        (string_idx,) = struct.unpack_from("<I", buf, off)
        out[i] = strings[string_idx]
    return out


@dataclass
class _Proto:
    shorty: str
    return_type: str
    parameters: tuple


def _all_protos(buf: bytes, header: DexHeader, strings: List[str], types: List[str]) -> List[_Proto]:
    out = [None] * header.proto_ids_size
    # proto_id_item: u4 shorty_idx, u4 return_type_idx, u4 parameters_off
    for i in range(header.proto_ids_size):
        off = header.proto_ids_off + i * 12
        shorty_idx, return_type_idx, parameters_off = struct.unpack_from("<III", buf, off)
        params = ()
        if parameters_off != 0:
            (size,) = struct.unpack_from("<I", buf, parameters_off)
            type_items_off = parameters_off + 4
            ids = struct.unpack_from(f"<{size}H", buf, type_items_off)
            params = tuple(types[i] for i in ids)
        out[i] = _Proto(
            shorty=strings[shorty_idx],
            return_type=types[return_type_idx],
            parameters=params,
        )
    return out


@dataclass
class _MethodId:
    class_idx: int
    proto_idx: int
    name_idx: int


def _all_method_ids(buf: bytes, header: DexHeader) -> List[_MethodId]:
    out = [None] * header.method_ids_size
    # method_id_item: u2 class_idx, u2 proto_idx, u4 name_idx
    for i in range(header.method_ids_size):
        off = header.method_ids_off + i * 8
        class_idx, proto_idx, name_idx = struct.unpack_from("<HHI", buf, off)
        out[i] = _MethodId(class_idx, proto_idx, name_idx)
    return out


# ---------------------------------------------------------------------------
# Class defs and class data
# ---------------------------------------------------------------------------

def iter_methods(dex_bytes: bytes, dex_entry_name: str) -> Iterator[JavaMethod]:
    """Yield one JavaMethod per method (direct + virtual) in the DEX."""
    header = parse_header(dex_bytes)
    strings = _all_strings(dex_bytes, header)
    types = _all_type_descriptors(dex_bytes, header, strings)
    protos = _all_protos(dex_bytes, header, strings, types)
    method_ids = _all_method_ids(dex_bytes, header)

    # class_def_item: u4 class_idx, u4 access_flags, u4 superclass_idx,
    #                 u4 interfaces_off, u4 source_file_idx,
    #                 u4 annotations_off, u4 class_data_off, u4 static_values_off
    cdef_size = 32
    for i in range(header.class_defs_size):
        off = header.class_defs_off + i * cdef_size
        (class_idx, _af, _sup, _ifo, _sfi, _ano, class_data_off, _sv) = struct.unpack_from("<IIIIIIII", dex_bytes, off)
        if class_data_off == 0:
            continue
        class_descriptor = types[class_idx]
        yield from _iter_class_data(
            dex_bytes, class_data_off,
            class_descriptor=class_descriptor,
            strings=strings, types=types, protos=protos,
            method_ids=method_ids, dex_entry_name=dex_entry_name,
        )


def _iter_class_data(buf, off, class_descriptor, strings, types, protos, method_ids, dex_entry_name):
    pos = off
    static_fields_size, pos = read_uleb128(buf, pos)
    instance_fields_size, pos = read_uleb128(buf, pos)
    direct_methods_size, pos = read_uleb128(buf, pos)
    virtual_methods_size, pos = read_uleb128(buf, pos)

    # Skip fields (each: ULEB128 field_idx_diff, ULEB128 access_flags).
    for _ in range(static_fields_size + instance_fields_size):
        _v, pos = read_uleb128(buf, pos)
        _v, pos = read_uleb128(buf, pos)

    def _read_methods(count, prev_method_idx_diff_base=0):
        running = prev_method_idx_diff_base
        nonlocal pos
        for _ in range(count):
            method_idx_diff, pos = read_uleb128(buf, pos)
            access_flags, pos = read_uleb128(buf, pos)
            _code_off, pos = read_uleb128(buf, pos)
            running += method_idx_diff
            mid = method_ids[running]
            proto = protos[mid.proto_idx]
            yield JavaMethod(
                class_descriptor=class_descriptor,
                name=strings[mid.name_idx],
                proto_shorty=proto.shorty,
                proto_params=proto.parameters,
                return_type=proto.return_type,
                access_flags=access_flags,
                dex_file=dex_entry_name,
            )

    # Direct methods (their indices are relative to themselves).
    direct_iter = list(_read_methods(direct_methods_size, 0))
    yield from direct_iter
    # Virtual methods restart their running index from 0.
    virtual_iter = list(_read_methods(virtual_methods_size, 0))
    yield from virtual_iter


# ---------------------------------------------------------------------------
# Convenience: enumerate all methods across multiple DEX entries
# ---------------------------------------------------------------------------

def enumerate_methods(dex_entries: dict) -> List[JavaMethod]:
    """dex_entries: mapping of {entry_name -> dex_bytes}."""
    all_methods: List[JavaMethod] = []
    for entry, data in sorted(dex_entries.items()):
        try:
            for m in iter_methods(data, entry):
                all_methods.append(m)
        except Exception as exc:  # pragma: no cover - defensive
            raise ValueError(f"failed to parse {entry}: {exc}") from exc
    return all_methods


__all__ = [
    "DexHeader",
    "parse_header",
    "iter_methods",
    "enumerate_methods",
    "read_uleb128",
    "read_sleb128",
]
