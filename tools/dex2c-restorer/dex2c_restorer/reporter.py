"""Render a Report into JSON and Markdown."""

from __future__ import annotations

import json
import os
from collections import Counter
from typing import List

from .models import Report


def write_json(report: Report, dest: str) -> None:
    with open(dest, "w", encoding="utf-8") as fh:
        json.dump(report.to_dict(), fh, indent=2, sort_keys=True)


def write_markdown(report: Report, dest: str) -> None:
    md = render_markdown(report)
    with open(dest, "w", encoding="utf-8") as fh:
        fh.write(md)


def render_markdown(report: Report) -> str:
    d = report.detection
    lines: List[str] = []
    lines.append(f"# dex2c-restorer report")
    lines.append("")
    lines.append(f"- **APK**: `{os.path.basename(report.apk_path)}`")
    lines.append(f"- **Size**: {_fmt_bytes(report.apk_size)}")
    lines.append(f"- **SHA-256**: `{report.apk_sha256}`")
    lines.append(f"- **Tool version**: {report.tool_version}")
    lines.append("")
    lines.append("## Detection")
    lines.append("")
    verdict = "**YES**" if d.is_dex2c else "**no**"
    lines.append(f"- Dex2C-transformed: {verdict}  (confidence {d.confidence:.2f})")
    if d.custom_loader_class:
        lines.append(f"- Custom loader hint: `{d.custom_loader_class}`")
    if d.candidate_libs:
        lines.append(f"- Candidate native libs:")
        for so in d.candidate_libs:
            lines.append(f"  - `{so}`")
    if d.signals:
        lines.append("- Signals:")
        for s in d.signals:
            lines.append(f"  - {s}")
    lines.append("")

    lines.append("## Methods")
    lines.append("")
    lines.append(f"- Total methods seen across DEX: **{report.methods_total}**")
    lines.append(f"- Native methods (incl. user + framework): **{report.native_methods_total}**")

    by_kind = Counter(m.match_kind for m in report.mappings)
    if by_kind:
        lines.append("")
        lines.append("Mapping breakdown:")
        for kind in ("long", "short", "ambiguous", "dynamic", "unmapped"):
            if by_kind.get(kind):
                lines.append(f"  - {kind}: {by_kind[kind]}")
    lines.append("")

    if report.libs:
        lines.append("## Libraries scanned")
        lines.append("")
        for so in report.libs:
            lines.append(f"- `{so}`")
        lines.append("")

    if report.mappings:
        lines.append("## Per-method mapping (first 50 unmapped/dynamic for triage)")
        lines.append("")
        priority_order = {"unmapped": 0, "dynamic": 1, "ambiguous": 2, "short": 3, "long": 4}
        sorted_maps = sorted(
            report.mappings,
            key=lambda m: (priority_order.get(m.match_kind, 9), m.method.signature),
        )
        sample = sorted_maps[:50]
        lines.append("| class | method | proto | kind | symbol(s) | lib |")
        lines.append("|---|---|---|---|---|---|")
        for m in sample:
            meth = m.method
            proto = "(" + "".join(meth.proto_params) + ")" + meth.return_type
            sym_part = ", ".join(s.name for s in m.matched_symbols) or "—"
            lib_part = ", ".join(sorted({s.soname for s in m.matched_symbols})) or "—"
            lines.append(
                f"| `{meth.class_dotted}` | `{meth.name}` | `{proto}` | "
                f"{m.match_kind} | `{sym_part}` | `{lib_part}` |"
            )
        if len(sorted_maps) > 50:
            lines.append("")
            lines.append(f"_… and {len(sorted_maps) - 50} more in `report.json`/`mapping.json`._")
        lines.append("")

    if report.warnings:
        lines.append("## Warnings")
        lines.append("")
        for w in report.warnings:
            lines.append(f"- {w}")
        lines.append("")

    return "\n".join(lines)


def _fmt_bytes(n: int) -> str:
    units = ["B", "KiB", "MiB", "GiB"]
    f = float(n)
    for u in units:
        if f < 1024 or u == units[-1]:
            return f"{f:.1f} {u}"
        f /= 1024
    return f"{n} B"
