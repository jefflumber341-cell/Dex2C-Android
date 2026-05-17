"""Heuristics for deciding whether an APK has been Dex2C-transformed.

Dex2C's signal pattern (drawn from the upstream project — github.com/amimo/dcc
and its forks) is fairly specific:

1. A custom Application loader, by default ``amimo.dcc.DccApplication``, is
   declared either in the AndroidManifest or appears as a class in the DEX.
   Production users sometimes override the loader name; we still look for the
   ``amimo/dcc/`` package.
2. A native library is bundled, conventionally named ``libnc.so`` or
   ``libstub.so``, that contains JNI exports of the form ``Java_*`` matching
   the protected methods.
3. Many Java methods that previously had bytecode now have ``native`` modifiers.
   Specifically, methods declared in user packages (not java/, kotlin/, android/)
   carrying ACC_NATIVE in significant numbers is unusual outside Dex2C/JNI-by-hand.

We score these signals and emit a 0..1 confidence.
"""

from __future__ import annotations

from typing import Iterable, List, Tuple

from .models import Detection, JavaMethod, NativeSymbol


_FRAMEWORK_PREFIXES = (
    "Ljava/", "Ljavax/", "Lkotlin/", "Lkotlinx/",
    "Landroid/", "Landroidx/", "Ldalvik/", "Lcom/google/android/",
    "Lcom/android/",
)


def is_user_class(class_descriptor: str) -> bool:
    return not any(class_descriptor.startswith(p) for p in _FRAMEWORK_PREFIXES)


def detect(
    methods: Iterable[JavaMethod],
    so_entries: list,
    manifest_strings: Iterable[str],
    symbols_per_lib: dict,  # {soname -> list[NativeSymbol]}
) -> Detection:
    methods = list(methods)
    user_native = [m for m in methods if m.is_native and is_user_class(m.class_descriptor)]
    user_method_total = sum(1 for m in methods if is_user_class(m.class_descriptor))

    signals: List[str] = []
    score = 0.0

    # Signal 1: custom loader class hint in manifest strings.
    custom_loader = None
    for s in manifest_strings:
        if "amimo.dcc" in s or "amimo/dcc" in s or "DccApplication" in s:
            custom_loader = s
            break
    if custom_loader:
        signals.append(f"manifest references Dex2C loader: {custom_loader!r}")
        score += 0.30

    # Signal 1b: amimo/dcc package present in DEX.
    has_amimo = any(m.class_descriptor.startswith("Lamimo/dcc/") for m in methods)
    if has_amimo:
        signals.append("DEX contains amimo/dcc/* classes")
        score += 0.25

    # Signal 2: candidate libnc.so / libstub.so entries.
    candidate_libs = []
    for so in so_entries:
        base = so.rsplit("/", 1)[-1].lower()
        if base in ("libnc.so", "libstub.so", "libdcc.so"):
            candidate_libs.append(so)
    if candidate_libs:
        signals.append(f"bundled candidate libs: {candidate_libs}")
        score += 0.25

    # Signal 3: any .so exporting Java_amimo_dcc_* symbols.
    matched_amimo_jni = []
    for so, syms in symbols_per_lib.items():
        for sym in syms:
            if sym.name.startswith("Java_amimo_dcc_"):
                matched_amimo_jni.append((so, sym.name))
                break
    if matched_amimo_jni:
        names = ", ".join(f"{so}:{n}" for so, n in matched_amimo_jni[:3])
        signals.append(f"native lib exports amimo/dcc JNI symbols ({names})")
        score += 0.25

    # Signal 4: high ratio of native methods in user classes.
    if user_method_total > 0:
        ratio = len(user_native) / user_method_total
        if ratio >= 0.05:
            signals.append(
                f"{len(user_native)} native methods in user classes "
                f"({ratio:.1%} of user methods) — unusual outside Dex2C/manual JNI"
            )
            score += min(0.20, ratio)

    # Signal 5: any .so exports "Java_<userclass>_*" matching DEX user classes.
    user_internal = {
        m.class_descriptor[1:-1]
        for m in methods
        if is_user_class(m.class_descriptor) and m.class_descriptor.startswith("L")
    }
    if user_internal and symbols_per_lib:
        from .jni import encode_short
        # Match by sample: build a small set of expected short prefixes.
        # We just need *any* user-method JNI symbol to confirm the pattern.
        matched_user_native = []
        for m in user_native[:200]:
            short = encode_short(m.class_descriptor, m.name)
            for so, syms in symbols_per_lib.items():
                if any(s.name == short or s.name.startswith(short + "__") for s in syms):
                    matched_user_native.append((so, short))
                    break
            if matched_user_native:
                break
        if matched_user_native:
            signals.append(
                f"native lib exports JNI symbol for user-class native method: {matched_user_native[0]}"
            )
            score += 0.20

    score = min(1.0, score)
    is_dex2c = score >= 0.50

    return Detection(
        is_dex2c=is_dex2c,
        confidence=score,
        signals=signals,
        candidate_libs=candidate_libs or [so for so in so_entries],
        custom_loader_class=custom_loader,
    )
