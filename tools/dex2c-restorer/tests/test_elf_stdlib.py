"""Smoke test for the pure-stdlib ELF reader.

We synthesize a tiny but valid 64-bit ELF .so with a single exported symbol
in .dynsym/.dynstr, and check the reader can find it.
"""

import struct

from dex2c_restorer.elf import _list_with_stdlib  # type: ignore


def _build_minimal_elf64(symbol: str = "Java_com_example_Foo_go") -> bytes:
    """Build a minimal little-endian ELF64 SO with a single FUNC export."""
    # Layout we'll produce:
    #   [Ehdr]                (0x40)
    #   [.dynstr blob]        ("\0" + symbol + "\0")
    #   [.dynsym blob]        (one null sym + one FUNC sym)
    #   [.shstrtab blob]      (".dynstr\0.dynsym\0.shstrtab\0")
    #   [Shdr * 4]            (NULL, .dynstr, .dynsym, .shstrtab)
    EHDR_SIZE = 0x40
    SHDR_SIZE = 0x40

    dynstr = b"\x00" + symbol.encode() + b"\x00"
    # dynsym: 2 entries, each 24 bytes.
    sym_null = b"\x00" * 24
    # st_name = 1 (offset of symbol in dynstr)
    # st_info = (STB_GLOBAL << 4) | STT_FUNC = (1 << 4) | 2 = 0x12
    # st_shndx = 1 (any non-undefined value)
    # st_value = 0x1000, st_size = 0x10
    sym_func = struct.pack("<IBBHQQ", 1, 0x12, 0, 1, 0x1000, 0x10)
    dynsym = sym_null + sym_func

    shstrtab = b"\x00.dynstr\x00.dynsym\x00.shstrtab\x00"
    name_dynstr = shstrtab.index(b".dynstr")
    name_dynsym = shstrtab.index(b".dynsym")
    name_shstr = shstrtab.index(b".shstrtab")

    # Lay out file offsets.
    off_dynstr = EHDR_SIZE
    off_dynsym = off_dynstr + len(dynstr)
    off_shstr = off_dynsym + len(dynsym)
    off_shdrs = off_shstr + len(shstrtab)

    # Build section headers.
    SHT_NULL = 0
    SHT_DYNSYM = 11
    SHT_STRTAB = 3
    # Elf64_Shdr: u4 sh_name, u4 sh_type, u8 sh_flags, u8 sh_addr,
    #             u8 sh_offset, u8 sh_size, u4 sh_link, u4 sh_info,
    #             u8 sh_addralign, u8 sh_entsize
    sh_null = struct.pack("<IIQQQQIIQQ", 0, SHT_NULL, 0, 0, 0, 0, 0, 0, 0, 0)
    sh_dynstr = struct.pack(
        "<IIQQQQIIQQ", name_dynstr, SHT_STRTAB, 0, 0, off_dynstr, len(dynstr), 0, 0, 1, 0
    )
    sh_dynsym = struct.pack(
        "<IIQQQQIIQQ",
        name_dynsym, SHT_DYNSYM, 0, 0, off_dynsym, len(dynsym), 1, 0, 8, 24,
    )
    sh_shstr = struct.pack(
        "<IIQQQQIIQQ", name_shstr, SHT_STRTAB, 0, 0, off_shstr, len(shstrtab), 0, 0, 1, 0
    )
    shdrs = sh_null + sh_dynstr + sh_dynsym + sh_shstr

    # Elf64_Ehdr.
    ei_pad = b"\x7fELF" + bytes([2, 1, 1, 0]) + b"\x00" * 8  # 16 bytes
    ehdr = ei_pad + struct.pack(
        "<HHIQQQIHHHHHH",
        3,           # e_type = ET_DYN
        0xB7,        # e_machine = EM_AARCH64
        1,           # e_version
        0,           # e_entry
        0,           # e_phoff
        off_shdrs,   # e_shoff
        0,           # e_flags
        EHDR_SIZE,   # e_ehsize
        0, 0,        # e_phentsize, e_phnum
        SHDR_SIZE,   # e_shentsize
        4,           # e_shnum
        3,           # e_shstrndx
    )
    assert len(ehdr) == EHDR_SIZE, len(ehdr)

    return ehdr + dynstr + dynsym + shstrtab + shdrs


def test_minimal_elf_reads_one_func_symbol():
    blob = _build_minimal_elf64("Java_com_example_Foo_go")
    syms = _list_with_stdlib(blob, "lib/arm64-v8a/libfake.so")
    names = [s.name for s in syms]
    assert "Java_com_example_Foo_go" in names
    sym = next(s for s in syms if s.name == "Java_com_example_Foo_go")
    assert sym.soname == "lib/arm64-v8a/libfake.so"
    assert sym.binding == "GLOBAL"


def test_minimal_elf_round_trip_with_jni_onload_check():
    blob = _build_minimal_elf64("Java_com_example_Foo_go")
    from dex2c_restorer.elf import has_jni_onload

    assert not has_jni_onload(blob)
