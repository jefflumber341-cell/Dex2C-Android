"""AndroidManifest.xml inspection.

We do *not* implement a full AXML parser. We do two things:

1. Try to parse the AXML string pool to extract referenced strings — that's
   enough to pick up library names, custom Application class names, and
   substrings like "amimo.dcc" used by Dex2C's default loader.

2. Provide a fallback: scan the binary AXML for UTF-16LE substrings, which
   reliably catches class names even on packed APKs.

If a tool wants stricter guarantees they should plug in `androguard` / `pyaxml`
later — the public API here returns a simple dict.
"""

from __future__ import annotations

import re
import struct
from typing import Iterable, Optional


def extract_strings_from_axml(axml: bytes) -> list:
    """Best-effort string extraction from a binary AXML resource.

    The AXML format starts with:
        u4 magic = 0x00080003
        u4 file_size
    followed by chunks. The first interesting chunk is a string pool:
        u4 type   (0x001C0001)
        u4 header_size
        u4 chunk_size
        u4 string_count
        u4 style_count
        u4 flags
        u4 strings_start
        u4 styles_start
        u4 string_offsets[string_count]
        ...string data starts at chunk_start + strings_start

    Strings are UTF-16LE (or UTF-8 if the UTF8_FLAG bit is set in flags).
    """
    if len(axml) < 8:
        return []
    if struct.unpack_from("<I", axml, 0)[0] != 0x00080003:
        return _fallback_utf16_scan(axml)

    # Walk chunks until we find the string pool.
    pos = 8
    while pos + 8 <= len(axml):
        ctype, header_size = struct.unpack_from("<HH", axml, pos)
        if pos + 8 > len(axml):
            break
        chunk_size = struct.unpack_from("<I", axml, pos + 4)[0]
        if ctype == 0x0001 and header_size >= 0x1c:  # RES_STRING_POOL_TYPE
            return _parse_string_pool(axml, pos, chunk_size)
        if chunk_size == 0:
            break
        pos += chunk_size
    return _fallback_utf16_scan(axml)


def _parse_string_pool(buf: bytes, start: int, chunk_size: int) -> list:
    if start + 0x1C > len(buf):
        return []
    string_count, _style_count, flags, strings_start, _styles_start = struct.unpack_from(
        "<IIIII", buf, start + 8
    )
    is_utf8 = bool(flags & 0x100)
    offsets_start = start + 0x1C
    if offsets_start + 4 * string_count > len(buf):
        return []
    offsets = struct.unpack_from(f"<{string_count}I", buf, offsets_start)
    data_start = start + strings_start
    data_end = start + chunk_size
    out = []
    for off in offsets:
        p = data_start + off
        if p < 0 or p >= data_end:
            continue
        try:
            if is_utf8:
                # Two ULEB-like length fields (utf16-len, utf8-len).
                _, p2 = _read_axml_len(buf, p, is_utf8=True)
                utf8_len, p3 = _read_axml_len(buf, p2, is_utf8=True)
                raw = buf[p3:p3 + utf8_len]
                out.append(raw.decode("utf-8", errors="replace"))
            else:
                u16_len, p2 = _read_axml_len(buf, p, is_utf8=False)
                raw = buf[p2:p2 + u16_len * 2]
                out.append(raw.decode("utf-16-le", errors="replace"))
        except Exception:
            continue
    return out


def _read_axml_len(buf: bytes, pos: int, is_utf8: bool):
    if is_utf8:
        b0 = buf[pos]
        if b0 & 0x80:
            b1 = buf[pos + 1]
            return ((b0 & 0x7F) << 8) | b1, pos + 2
        return b0, pos + 1
    h0 = struct.unpack_from("<H", buf, pos)[0]
    if h0 & 0x8000:
        h1 = struct.unpack_from("<H", buf, pos + 2)[0]
        return ((h0 & 0x7FFF) << 16) | h1, pos + 4
    return h0, pos + 2


_PRINTABLE_RE = re.compile(rb"(?:[\x20-\x7e]\x00){4,}")


def _fallback_utf16_scan(buf: bytes) -> list:
    out = []
    for m in _PRINTABLE_RE.finditer(buf):
        try:
            out.append(m.group(0).decode("utf-16-le"))
        except UnicodeDecodeError:
            pass
    return out


# ---------------------------------------------------------------------------
# Higher-level lookups
# ---------------------------------------------------------------------------

DEX2C_LOADER_HINTS = (
    "amimo.dcc",
    "amimo/dcc",
    "DccApplication",
    "amimo.dcc.DccApplication",
)


def find_application_class_hint(strings: Iterable[str]) -> Optional[str]:
    """Look for a Dex2C loader class in the manifest strings."""
    for s in strings:
        for hint in DEX2C_LOADER_HINTS:
            if hint in s:
                return s
    return None
