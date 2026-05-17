"""JNI symbol name encoding/decoding.

Reference: Java SE Native Method Naming, JNI Specification chapter 11.
https://docs.oracle.com/en/java/javase/17/docs/specs/jni/design.html

A JNI symbol has the form:

    short:  Java_<mangled_class>_<mangled_method>
    long:   Java_<mangled_class>_<mangled_method>__<mangled_arg_signature>

Where the mangling rules are:

    /     -> _
    _     -> _1
    ;     -> _2
    [     -> _3
    Unicode char outside [0-9A-Za-z_] -> _0XXXX (4 lowercase hex digits)
"""

from __future__ import annotations

import re
from typing import Iterable


# ---------------------------------------------------------------------------
# Encoding
# ---------------------------------------------------------------------------

def _mangle_unit(s: str) -> str:
    """Mangle one component (class, method name, or argument signature)."""
    out = []
    for ch in s:
        cp = ord(ch)
        if ch == "/" or ch == ".":
            out.append("_")
        elif ch == "_":
            out.append("_1")
        elif ch == ";":
            out.append("_2")
        elif ch == "[":
            out.append("_3")
        elif ("0" <= ch <= "9") or ("A" <= ch <= "Z") or ("a" <= ch <= "z"):
            out.append(ch)
        else:
            out.append("_0%04x" % cp)
    return "".join(out)


def encode_short(class_descriptor: str, method_name: str) -> str:
    """Encode the short JNI symbol name.

    class_descriptor: "Lcom/example/Foo;" or "com/example/Foo" or "com.example.Foo"
    method_name:      "doStuff"
    """
    cls = _normalize_class_internal(class_descriptor)
    return "Java_" + _mangle_unit(cls) + "_" + _mangle_unit(method_name)


def encode_long(class_descriptor: str, method_name: str, args: Iterable[str]) -> str:
    """Encode the long (overload-disambiguated) JNI symbol name.

    args: iterable of DEX type descriptors, e.g. ("Landroid/os/Bundle;", "I")
    """
    short = encode_short(class_descriptor, method_name)
    arg_sig = "".join(args)
    return short + "__" + _mangle_unit(arg_sig)


def _normalize_class_internal(descriptor: str) -> str:
    """Return JVM-internal form: 'com/example/Foo' (no leading L, no trailing ;)."""
    s = descriptor
    if s.startswith("L") and s.endswith(";"):
        s = s[1:-1]
    return s.replace(".", "/")


# ---------------------------------------------------------------------------
# Decoding (best-effort; JNI mangling is not reversible for arbitrary text,
# but it is for symbols that came from real Java identifiers)
# ---------------------------------------------------------------------------

_HEX_ESC = re.compile(r"_0([0-9a-fA-F]{4})")


def _demangle_unit(s: str) -> str:
    # Replace _0XXXX escapes first.
    def _hex(m):
        return chr(int(m.group(1), 16))
    s = _HEX_ESC.sub(_hex, s)
    # Now process the remaining underscore escapes left-to-right.
    out = []
    i = 0
    while i < len(s):
        ch = s[i]
        if ch == "_" and i + 1 < len(s):
            n = s[i + 1]
            if n == "1":
                out.append("_")
                i += 2
                continue
            if n == "2":
                out.append(";")
                i += 2
                continue
            if n == "3":
                out.append("[")
                i += 2
                continue
            # Bare underscore = '/'.
            out.append("/")
            i += 1
            continue
        out.append(ch)
        i += 1
    return "".join(out)


def decode_jni_symbol(symbol: str) -> dict:
    """Best-effort decode of a Java_* symbol.

    Returns a dict {"class": "...", "method": "...", "arg_sig": "..." | None}.
    The split between class and method portions is *ambiguous* in the short
    form when the class name itself contains underscores, because '_' is the
    separator AND a legal mangled character. We return the most likely split
    (last unescaped underscore as the class/method boundary), but callers that
    have additional context (a list of known classes from DEX) should use
    decode_jni_symbol_with_classes() instead.
    """
    if not symbol.startswith("Java_"):
        return {"class": None, "method": None, "arg_sig": None}
    body = symbol[len("Java_"):]
    arg_sig = None
    if "__" in body:
        head, _, tail = body.partition("__")
        body = head
        arg_sig = _demangle_unit(tail)
    # Split on the last underscore that is NOT part of an escape (_1/_2/_3/_0XXXX).
    boundaries = _unescaped_underscore_positions(body)
    if not boundaries:
        return {"class": None, "method": _demangle_unit(body), "arg_sig": arg_sig}
    cut = boundaries[-1]
    cls = _demangle_unit(body[:cut])
    mth = _demangle_unit(body[cut + 1:])
    return {"class": cls, "method": mth, "arg_sig": arg_sig}


def decode_jni_symbol_with_classes(symbol: str, known_classes_internal: Iterable[str]) -> dict:
    """Disambiguate the class/method split using a set of known internal class names.

    known_classes_internal: e.g. {"com/musk/dex2c/MainActivity", ...}
    """
    base = decode_jni_symbol(symbol)
    if base["class"] is None:
        return base
    body = symbol[len("Java_"):]
    if "__" in body:
        body = body.split("__", 1)[0]

    known = set(known_classes_internal)
    # Try every unescaped underscore position from the longest class prefix down.
    for cut in reversed(_unescaped_underscore_positions(body)):
        cls = _demangle_unit(body[:cut])
        if cls in known:
            return {
                "class": cls,
                "method": _demangle_unit(body[cut + 1:]),
                "arg_sig": base["arg_sig"],
            }
    return base


def _unescaped_underscore_positions(body: str) -> list:
    """Return indices of underscores in `body` that act as separators
    (i.e. not part of _1/_2/_3/_0XXXX escapes that follow another underscore)."""
    positions = []
    i = 0
    n = len(body)
    while i < n:
        ch = body[i]
        if ch == "_":
            # This underscore may itself be the start of an escape sequence.
            if i + 1 < n and body[i + 1] in "0123":
                if body[i + 1] == "0" and i + 5 < n and all(c in "0123456789abcdefABCDEF" for c in body[i + 2:i + 6]):
                    i += 6
                    continue
                if body[i + 1] in "123":
                    i += 2
                    continue
            # Plain separator underscore.
            positions.append(i)
            i += 1
            continue
        i += 1
    return positions


__all__ = [
    "encode_short",
    "encode_long",
    "decode_jni_symbol",
    "decode_jni_symbol_with_classes",
]
