"""Generate the restoration plan: smali patches + helper scripts."""

from __future__ import annotations

import json
import os
from importlib import resources
from typing import Iterable, List

from .models import MethodMapping


def _proto_string(method) -> str:
    return "(" + "".join(method.proto_params) + ")" + method.return_type


def build_smali_patches(mappings: Iterable[MethodMapping]) -> list:
    out = []
    for m in mappings:
        meth = m.method
        if not meth.is_native:
            continue
        # Use the first matched symbol name when available; otherwise note the
        # most likely symbol from JNI mangling so the stub is still useful.
        if m.matched_symbols:
            sym_name = m.matched_symbols[0].name
            so = m.matched_symbols[0].soname
        else:
            from .jni import encode_short
            sym_name = encode_short(meth.class_descriptor, meth.name) + " (unmapped)"
            so = ""
        out.append({
            "class_descriptor": meth.class_descriptor,
            "method_name": meth.name,
            "method_proto": _proto_string(meth),
            "native_symbol": sym_name,
            "library": so,
            "match_kind": m.match_kind,
            "notes": m.notes,
        })
    return out


def write_restoration_plan(out_dir: str, patches: list) -> None:
    os.makedirs(out_dir, exist_ok=True)
    patches_dir = os.path.join(out_dir, "patches")
    os.makedirs(patches_dir, exist_ok=True)

    with open(os.path.join(patches_dir, "smali_patches.json"), "w", encoding="utf-8") as fh:
        json.dump(patches, fh, indent=2)

    _copy_template("apply_patches.py.tmpl", os.path.join(patches_dir, "apply_patches.py"), executable=True)
    _copy_template("apply_restoration.sh.tmpl", os.path.join(patches_dir, "apply_restoration.sh"), executable=True)

    readme = (
        "# Restoration plan\n\n"
        "Run the end-to-end script:\n\n"
        "```bash\n"
        "./apply_restoration.sh path/to/input.apk path/to/output.apk\n"
        "```\n\n"
        "Or apply the patches manually:\n\n"
        "```bash\n"
        "apktool d -f -o unpacked input.apk\n"
        "python3 apply_patches.py unpacked smali_patches.json\n"
        "apktool b -o restored.apk unpacked\n"
        "apksigner sign --ks ~/.android/debug.keystore restored.apk\n"
        "```\n\n"
        "Each patched method now throws `UnsupportedOperationException`, naming\n"
        "the original native symbol. The class structure is fully visible to\n"
        "decompilers (jadx, JEB, etc.).\n"
    )
    with open(os.path.join(patches_dir, "README.md"), "w", encoding="utf-8") as fh:
        fh.write(readme)


def _copy_template(template_name: str, dest_path: str, executable: bool) -> None:
    # Read the template via importlib.resources so it works inside a wheel.
    pkg = "dex2c_restorer.templates"
    try:
        with resources.files(pkg).joinpath(template_name).open("rb") as src:
            data = src.read()
    except AttributeError:  # pragma: no cover - py3.8
        with resources.open_binary(pkg, template_name) as src:
            data = src.read()
    with open(dest_path, "wb") as dst:
        dst.write(data)
    if executable:
        try:
            os.chmod(dest_path, 0o755)
        except OSError:  # pragma: no cover - non-POSIX
            pass
