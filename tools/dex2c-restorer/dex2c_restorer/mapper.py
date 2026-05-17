"""Map Java native methods to native ELF symbols.

For each native Java method, JNI lookup tries the *short* symbol name first,
then falls back to the *long* (overload-disambiguated) name. We do the same in
reverse: for each native method, build both candidates and look them up in the
union of exported symbols from every candidate .so.

Methods registered dynamically via ``RegisterNatives`` won't be found this way
— we mark those as ``dynamic``. The presence of a ``JNI_OnLoad`` export and
the absence of static matches together strongly imply dynamic registration.
"""

from __future__ import annotations

from typing import Dict, Iterable, List

from .jni import encode_long, encode_short
from .models import JavaMethod, MethodMapping, NativeSymbol


def build_symbol_index(symbols_per_lib: Dict[str, List[NativeSymbol]]) -> Dict[str, List[NativeSymbol]]:
    """Index symbols by exact name, across all libraries."""
    index: Dict[str, List[NativeSymbol]] = {}
    for soname, syms in symbols_per_lib.items():
        for s in syms:
            index.setdefault(s.name, []).append(s)
    return index


def map_methods(
    native_methods: Iterable[JavaMethod],
    symbols_per_lib: Dict[str, List[NativeSymbol]],
    libs_have_jni_onload: Dict[str, bool],
) -> List[MethodMapping]:
    index = build_symbol_index(symbols_per_lib)
    any_onload = any(libs_have_jni_onload.values())

    out: List[MethodMapping] = []
    for m in native_methods:
        short = encode_short(m.class_descriptor, m.name)
        long_ = encode_long(m.class_descriptor, m.name, m.proto_params)

        long_hits = index.get(long_, [])
        short_hits = index.get(short, [])

        if long_hits:
            kind = "long"
            matched = long_hits
        elif short_hits and len(short_hits) == 1:
            kind = "short"
            matched = short_hits
        elif short_hits:
            kind = "ambiguous"
            matched = short_hits
        elif any_onload:
            kind = "dynamic"
            matched = []
        else:
            kind = "unmapped"
            matched = []

        notes = ""
        if kind == "ambiguous":
            sonames = ", ".join(sorted({s.soname for s in matched}))
            notes = f"short-form match in multiple libraries ({sonames})"
        elif kind == "dynamic":
            notes = "no static JNI symbol; library has JNI_OnLoad — likely RegisterNatives"
        elif kind == "unmapped":
            notes = "no matching exported JNI symbol"

        out.append(MethodMapping(
            method=m,
            matched_symbols=matched,
            match_kind=kind,
            notes=notes,
        ))
    return out
