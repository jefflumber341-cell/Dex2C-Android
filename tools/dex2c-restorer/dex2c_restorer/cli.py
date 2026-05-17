"""Command-line entry point.

Subcommands:

    scan     <apk>             # detection + summary
    map      <apk> -o <dir>    # write mapping.json (and report)
    restore  <apk> -o <dir>    # full plan: report + mapping + smali patches
    report   <apk> -o <dir>    # report only

Global flags:
    --json                     # also print machine-readable JSON to stdout
    --quiet                    # suppress human-readable banner
    --version
"""

from __future__ import annotations

import argparse
import json
import os
import sys
from typing import List

from . import __version__
from .apk import (
    extract_to,
    list_dex_entries,
    list_so_entries,
    open_apk,
    read_dex_entries,
    read_so_entries,
    safe_read,
    sha256_of_file,
    file_size,
)
from .detector import detect, is_user_class
from .dex import enumerate_methods
from .elf import backend_name as elf_backend_name
from .elf import has_jni_onload, list_exported_symbols
from .manifest import extract_strings_from_axml
from .mapper import map_methods
from .models import Report
from .reporter import write_json as write_report_json
from .reporter import write_markdown
from .restorer import build_smali_patches, write_restoration_plan


# ---------------------------------------------------------------------------
# Pipeline helpers
# ---------------------------------------------------------------------------

def _build_report(apk_path: str) -> Report:
    if not os.path.isfile(apk_path):
        raise SystemExit(f"error: {apk_path}: file not found")

    sha = sha256_of_file(apk_path)
    size = file_size(apk_path)

    warnings: List[str] = []

    with open_apk(apk_path) as zf:
        # 1. Manifest strings.
        manifest_bytes = safe_read(zf, "AndroidManifest.xml")
        manifest_strings = extract_strings_from_axml(manifest_bytes) if manifest_bytes else []

        # 2. DEX methods.
        dex_entries = read_dex_entries(zf)
        if not dex_entries:
            warnings.append("no classes*.dex entries — APK may be packed at the root level")
            methods = []
        else:
            try:
                methods = enumerate_methods(dex_entries)
            except Exception as exc:
                warnings.append(f"DEX parse error: {exc}")
                methods = []

        # 3. .so symbols.
        so_entries = list_so_entries(zf)
        symbols_per_lib = {}
        onload_per_lib = {}
        for so in so_entries:
            data = zf.read(so)
            try:
                syms = list_exported_symbols(data, so)
            except Exception as exc:
                warnings.append(f"ELF parse error in {so}: {exc}")
                syms = []
            symbols_per_lib[so] = syms
            try:
                onload_per_lib[so] = has_jni_onload(data)
            except Exception:
                onload_per_lib[so] = False

    # 4. Detection.
    detection = detect(methods, so_entries, manifest_strings, symbols_per_lib)

    # 5. Mapping (only for native methods in user-controlled classes).
    native_user_methods = [
        m for m in methods if m.is_native and is_user_class(m.class_descriptor)
    ]
    mappings = map_methods(native_user_methods, symbols_per_lib, onload_per_lib)

    return Report(
        apk_path=apk_path,
        apk_sha256=sha,
        apk_size=size,
        detection=detection,
        methods_total=len(methods),
        native_methods_total=sum(1 for m in methods if m.is_native),
        mappings=mappings,
        libs=so_entries,
        warnings=warnings,
        tool_version=__version__,
    )


def _print_summary(report: Report, *, quiet: bool) -> None:
    if quiet:
        return
    d = report.detection
    print(f"APK    : {report.apk_path}")
    print(f"SHA256 : {report.apk_sha256}")
    print(f"Size   : {report.apk_size:,} bytes")
    print(f"ELF backend: {elf_backend_name()}")
    print()
    print(f"Dex2C-transformed: {'YES' if d.is_dex2c else 'no'} (confidence {d.confidence:.2f})")
    if d.custom_loader_class:
        print(f"  loader hint   : {d.custom_loader_class!r}")
    if d.candidate_libs:
        print("  candidate libs:")
        for so in d.candidate_libs:
            print(f"    - {so}")
    if d.signals:
        print("  signals:")
        for s in d.signals:
            print(f"    + {s}")
    print()
    print(f"methods total          : {report.methods_total}")
    print(f"native methods total   : {report.native_methods_total}")
    if report.mappings:
        from collections import Counter
        kinds = Counter(m.match_kind for m in report.mappings)
        print(f"native method mapping  : {dict(kinds)}")
    if report.warnings:
        print("warnings:")
        for w in report.warnings:
            print(f"  ! {w}")


# ---------------------------------------------------------------------------
# Subcommand handlers
# ---------------------------------------------------------------------------

def cmd_scan(args) -> int:
    report = _build_report(args.apk)
    _print_summary(report, quiet=args.quiet)
    if args.json:
        json.dump(report.to_dict(), sys.stdout, indent=2)
        sys.stdout.write("\n")
    return 0 if report.detection.is_dex2c else 0  # scan is informational; never fails on detection


def cmd_map(args) -> int:
    report = _build_report(args.apk)
    out_dir = args.out
    os.makedirs(out_dir, exist_ok=True)
    mapping_path = os.path.join(out_dir, "mapping.json")
    with open(mapping_path, "w", encoding="utf-8") as fh:
        json.dump([m.to_dict() for m in report.mappings], fh, indent=2)
    write_report_json(report, os.path.join(out_dir, "report.json"))
    write_markdown(report, os.path.join(out_dir, "report.md"))
    _print_summary(report, quiet=args.quiet)
    if not args.quiet:
        print(f"\nwrote: {mapping_path}")
    if args.json:
        json.dump(report.to_dict(), sys.stdout, indent=2)
        sys.stdout.write("\n")
    return 0


def cmd_report(args) -> int:
    report = _build_report(args.apk)
    out_dir = args.out
    os.makedirs(out_dir, exist_ok=True)
    write_report_json(report, os.path.join(out_dir, "report.json"))
    write_markdown(report, os.path.join(out_dir, "report.md"))
    _print_summary(report, quiet=args.quiet)
    if not args.quiet:
        print(f"\nwrote: {os.path.join(out_dir, 'report.json')}")
        print(f"wrote: {os.path.join(out_dir, 'report.md')}")
    if args.json:
        json.dump(report.to_dict(), sys.stdout, indent=2)
        sys.stdout.write("\n")
    return 0


def cmd_restore(args) -> int:
    report = _build_report(args.apk)
    out_dir = args.out
    os.makedirs(out_dir, exist_ok=True)

    write_report_json(report, os.path.join(out_dir, "report.json"))
    write_markdown(report, os.path.join(out_dir, "report.md"))

    mapping_path = os.path.join(out_dir, "mapping.json")
    with open(mapping_path, "w", encoding="utf-8") as fh:
        json.dump([m.to_dict() for m in report.mappings], fh, indent=2)

    if args.unpack:
        with open_apk(args.apk) as zf:
            extract_to(zf, os.path.join(out_dir, "unpacked"))

    patches = build_smali_patches(report.mappings)
    write_restoration_plan(out_dir, patches)

    _print_summary(report, quiet=args.quiet)
    if not args.quiet:
        print()
        print(f"wrote: {os.path.join(out_dir, 'report.json')}")
        print(f"wrote: {os.path.join(out_dir, 'report.md')}")
        print(f"wrote: {mapping_path}")
        print(f"wrote: {os.path.join(out_dir, 'patches', 'smali_patches.json')}")
        print(f"wrote: {os.path.join(out_dir, 'patches', 'apply_patches.py')}")
        print(f"wrote: {os.path.join(out_dir, 'patches', 'apply_restoration.sh')}")
        print()
        print("next: run patches/apply_restoration.sh <input.apk> [<output.apk>]")
    if args.json:
        json.dump(report.to_dict(), sys.stdout, indent=2)
        sys.stdout.write("\n")
    return 0


# ---------------------------------------------------------------------------
# Argparse plumbing
# ---------------------------------------------------------------------------

def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(
        prog="dex2c-restorer",
        description="Detect Dex2C transformation in APKs and emit a restoration plan.",
    )
    p.add_argument("--version", action="version", version=f"dex2c-restorer {__version__}")

    sub = p.add_subparsers(dest="cmd", required=True)

    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--json", action="store_true", help="also emit JSON to stdout")
    common.add_argument("--quiet", action="store_true", help="suppress human-readable banner")

    sp = sub.add_parser("scan", parents=[common], help="detection + summary")
    sp.add_argument("apk")
    sp.set_defaults(func=cmd_scan)

    sp = sub.add_parser("map", parents=[common], help="write mapping.json + report")
    sp.add_argument("apk")
    sp.add_argument("-o", "--out", required=True, help="output directory")
    sp.set_defaults(func=cmd_map)

    sp = sub.add_parser("report", parents=[common], help="report only")
    sp.add_argument("apk")
    sp.add_argument("-o", "--out", required=True, help="output directory")
    sp.set_defaults(func=cmd_report)

    sp = sub.add_parser("restore", parents=[common], help="full restoration plan")
    sp.add_argument("apk")
    sp.add_argument("-o", "--out", required=True, help="output directory")
    sp.add_argument("--unpack", action="store_true",
                    help="also extract APK to <out>/unpacked/ for reference")
    sp.set_defaults(func=cmd_restore)

    return p


def main(argv=None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
