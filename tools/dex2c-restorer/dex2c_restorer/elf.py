"""ELF .so analyzer.

Two backends:

1. **stdlib** — pure-Python ELF reader. Parses the ELF header, finds the
   `.dynsym` / `.dynstr` sections (we always look at the dynamic symbol table
   because that's what the runtime linker uses for JNI lookup), and lists
   exported function symbols.

2. **lief** — used automatically if the `lief` package is importable. It
   handles edge cases (compressed sections, fancy GNU hashes, packed ELFs)
   better than our minimal reader.

Public surface:

    list_exported_symbols(elf_bytes) -> list[NativeSymbol-like dicts]
    has_jni_onload(elf_bytes) -> bool
    backend_name() -> "lief" | "stdlib"
"""

from __future__ import annotations

import struct
from typing import List

from .models import NativeSymbol


_USE_LIEF = False
try:  # pragma: no cover - optional path
    import lief  # type: ignore
    _USE_LIEF = True
except Exception:
    _USE_LIEF = False


def backend_name() -> str:
    return "lief" if _USE_LIEF else "stdlib"


# ---------------------------------------------------------------------------
# Public API
# ---------------------------------------------------------------------------

def list_exported_symbols(elf_bytes: bytes, soname: str) -> List[NativeSymbol]:
    if _USE_LIEF:
        return _list_with_lief(elf_bytes, soname)
    return _list_with_stdlib(elf_bytes, soname)


def has_jni_onload(elf_bytes: bytes) -> bool:
    for sym in list_exported_symbols(elf_bytes, soname="?"):
        if sym.name in ("JNI_OnLoad", "JNI_OnUnload"):
            return True
    return False


# ---------------------------------------------------------------------------
# LIEF backend
# ---------------------------------------------------------------------------

def _list_with_lief(data: bytes, soname: str) -> List[NativeSymbol]:  # pragma: no cover
    binary = lief.parse(list(data))
    out: List[NativeSymbol] = []
    if binary is None:
        return out
    for sym in binary.exported_functions:
        # lief gives us either Symbol objects or strings depending on version.
        if isinstance(sym, str):
            out.append(NativeSymbol(name=sym, soname=soname))
        else:
            out.append(NativeSymbol(
                name=getattr(sym, "name", ""),
                soname=soname,
                address=getattr(sym, "address", None) or getattr(sym, "value", None),
                size=getattr(sym, "size", None),
                binding=str(getattr(sym, "binding", "")),
            ))
    # Some packed binaries report no exports via lief.exported_functions; fall
    # back to dynamic_symbols filtered to FUNC + DEFINED.
    if not out:
        for sym in getattr(binary, "dynamic_symbols", []):
            try:
                if str(getattr(sym, "type", "")).endswith("FUNC") and not sym.is_imported:
                    out.append(NativeSymbol(
                        name=sym.name,
                        soname=soname,
                        address=getattr(sym, "value", None),
                        size=getattr(sym, "size", None),
                        binding=str(getattr(sym, "binding", "")),
                    ))
            except Exception:
                continue
    return out


# ---------------------------------------------------------------------------
# Pure-stdlib backend (32-bit and 64-bit ELF, little-endian)
# ---------------------------------------------------------------------------

ET_DYN = 3
SHT_DYNSYM = 11
SHT_STRTAB = 3
STT_FUNC = 2
STB_GLOBAL = 1
STB_WEAK = 2

# Section header indices that map to what we want
_SHN_UNDEF = 0


def _list_with_stdlib(data: bytes, soname: str) -> List[NativeSymbol]:
    if len(data) < 0x40 or data[:4] != b"\x7fELF":
        return []
    ei_class = data[4]            # 1 = 32-bit, 2 = 64-bit
    ei_data = data[5]             # 1 = little-endian
    if ei_data != 1:
        # Big-endian Android ELFs are essentially nonexistent.
        return []
    is_64 = ei_class == 2

    if is_64:
        return _read_dynsym_64(data, soname)
    return _read_dynsym_32(data, soname)


def _read_dynsym_64(data: bytes, soname: str) -> List[NativeSymbol]:
    # Elf64_Ehdr fields we need:
    e_shoff = struct.unpack_from("<Q", data, 0x28)[0]
    e_shentsize = struct.unpack_from("<H", data, 0x3A)[0]
    e_shnum = struct.unpack_from("<H", data, 0x3C)[0]
    e_shstrndx = struct.unpack_from("<H", data, 0x3E)[0]

    sections = []
    for i in range(e_shnum):
        off = e_shoff + i * e_shentsize
        sh_name, sh_type, _flags, _addr, sh_offset, sh_size, sh_link, _info, _align, sh_entsize = \
            struct.unpack_from("<IIQQQQIIQQ", data, off)
        sections.append((sh_name, sh_type, sh_offset, sh_size, sh_link, sh_entsize))

    if e_shstrndx >= len(sections):
        return []
    _shn, _sht, shstr_off, shstr_size, _link, _es = sections[e_shstrndx]
    shstr_blob = data[shstr_off:shstr_off + shstr_size]

    dynsym = None
    dynstr_blob = b""
    for s in sections:
        sh_name, sh_type, sh_off, sh_size, sh_link, sh_entsize = s
        name = _cstr(shstr_blob, sh_name)
        if sh_type == SHT_DYNSYM and name == ".dynsym":
            dynsym = (sh_off, sh_size, sh_link, sh_entsize)
        if sh_type == SHT_STRTAB and name == ".dynstr":
            dynstr_blob = data[sh_off:sh_off + sh_size]
    if dynsym is None:
        return []

    sh_off, sh_size, sh_link, sh_entsize = dynsym
    # If we didn't find .dynstr by name, follow sh_link.
    if not dynstr_blob and sh_link < len(sections):
        _n, _t, lo, ls, *_ = sections[sh_link]
        dynstr_blob = data[lo:lo + ls]

    out: List[NativeSymbol] = []
    count = sh_size // sh_entsize
    for i in range(count):
        off = sh_off + i * sh_entsize
        # Elf64_Sym: u4 st_name, u1 st_info, u1 st_other, u2 st_shndx, u8 st_value, u8 st_size
        st_name, st_info, _st_other, st_shndx, st_value, st_size = \
            struct.unpack_from("<IBBHQQ", data, off)
        st_type = st_info & 0xF
        st_bind = st_info >> 4
        if st_type != STT_FUNC:
            continue
        if st_shndx == _SHN_UNDEF:
            continue  # imported, not exported
        name = _cstr(dynstr_blob, st_name)
        if not name:
            continue
        out.append(NativeSymbol(
            name=name,
            soname=soname,
            address=st_value,
            size=st_size,
            binding={STB_GLOBAL: "GLOBAL", STB_WEAK: "WEAK"}.get(st_bind, str(st_bind)),
        ))
    return out


def _read_dynsym_32(data: bytes, soname: str) -> List[NativeSymbol]:
    e_shoff = struct.unpack_from("<I", data, 0x20)[0]
    e_shentsize = struct.unpack_from("<H", data, 0x2E)[0]
    e_shnum = struct.unpack_from("<H", data, 0x30)[0]
    e_shstrndx = struct.unpack_from("<H", data, 0x32)[0]

    sections = []
    for i in range(e_shnum):
        off = e_shoff + i * e_shentsize
        sh_name, sh_type, _flags, _addr, sh_offset, sh_size, sh_link, _info, _align, sh_entsize = \
            struct.unpack_from("<IIIIIIIIII", data, off)
        sections.append((sh_name, sh_type, sh_offset, sh_size, sh_link, sh_entsize))

    if e_shstrndx >= len(sections):
        return []
    _n, _t, shstr_off, shstr_size, _l, _es = sections[e_shstrndx]
    shstr_blob = data[shstr_off:shstr_off + shstr_size]

    dynsym = None
    dynstr_blob = b""
    for s in sections:
        sh_name, sh_type, sh_off, sh_size, sh_link, sh_entsize = s
        name = _cstr(shstr_blob, sh_name)
        if sh_type == SHT_DYNSYM and name == ".dynsym":
            dynsym = (sh_off, sh_size, sh_link, sh_entsize)
        if sh_type == SHT_STRTAB and name == ".dynstr":
            dynstr_blob = data[sh_off:sh_off + sh_size]
    if dynsym is None:
        return []
    sh_off, sh_size, sh_link, sh_entsize = dynsym
    if not dynstr_blob and sh_link < len(sections):
        _n, _t, lo, ls, *_ = sections[sh_link]
        dynstr_blob = data[lo:lo + ls]

    out: List[NativeSymbol] = []
    count = sh_size // sh_entsize
    for i in range(count):
        off = sh_off + i * sh_entsize
        # Elf32_Sym: u4 st_name, u4 st_value, u4 st_size, u1 st_info, u1 st_other, u2 st_shndx
        st_name, st_value, st_size, st_info, _st_other, st_shndx = \
            struct.unpack_from("<IIIBBH", data, off)
        st_type = st_info & 0xF
        st_bind = st_info >> 4
        if st_type != STT_FUNC:
            continue
        if st_shndx == _SHN_UNDEF:
            continue
        name = _cstr(dynstr_blob, st_name)
        if not name:
            continue
        out.append(NativeSymbol(
            name=name,
            soname=soname,
            address=st_value,
            size=st_size,
            binding={STB_GLOBAL: "GLOBAL", STB_WEAK: "WEAK"}.get(st_bind, str(st_bind)),
        ))
    return out


def _cstr(blob: bytes, off: int) -> str:
    if off >= len(blob):
        return ""
    end = blob.find(b"\x00", off)
    if end < 0:
        end = len(blob)
    return blob[off:end].decode("utf-8", errors="replace")
