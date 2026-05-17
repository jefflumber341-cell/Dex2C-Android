# dex2c-restorer

A reverse-engineering aid for APKs that have been processed by **Dex2C** (the Dalvik-to-C++ compiler used by this project's backend).

## Honest scope

Dex2C replaces selected Java methods with `native` stubs and moves their behavior into a generated `.so` library. **Full bytecode recovery is a research-grade problem** that requires a native decompiler plus a custom lifter. This tool does not pretend otherwise.

What it actually does, well:

| Capability | Status |
| --- | --- |
| Detect that an APK has been Dex2C-transformed | yes |
| Enumerate every Java `native` method introduced by the transformation | yes |
| Map each Java native method to its symbol in the bundled `.so` files (statically registered methods) | yes |
| Detect dynamically-registered methods (`RegisterNatives`) and report them | yes |
| Generate a restoration plan: smali patches that replace native stubs with `throw new UnsupportedOperationException(...)` so jadx/JEB show the full class structure | yes |
| Recover the original Java/Kotlin source from the C++ | **no** (and no honest tool can without RE work per app) |

## Install

```bash
cd tools/dex2c-restorer
pip install -e .
# Optional, for richer ELF analysis:
pip install -e .[elf]
```

The core tool has zero third-party runtime dependencies; it works on a stock Python 3.9+. The `[elf]` extra pulls in [LIEF](https://lief.re/) for more accurate symbol enumeration, but a pure-stdlib ELF reader is included as fallback.

## CLI

```text
dex2c-restorer scan     <app.apk>           # detect + summary
dex2c-restorer map      <app.apk> -o out/   # write JSON mapping of methods <-> symbols
dex2c-restorer restore  <app.apk> -o out/   # full restoration plan (smali patches + scripts)
dex2c-restorer report   <app.apk> -o out/   # JSON + Markdown report only
```

Each command also accepts `--json` to print machine-readable output to stdout.

## What "restore" produces

```
out/
  report.json                  # full structured report
  report.md                    # human-readable
  mapping.json                 # method <-> native-symbol mapping
  unpacked/                    # the unzipped APK (read-only reference)
  patches/
    smali_patches.json         # one entry per native method to be patched
    apply_patches.py           # applies the patches to a baksmali'd tree
    apply_restoration.sh       # end-to-end: apktool d -> patch -> apktool b -> sign
    README.md                  # how to run the above
```

The patches replace each `native` modifier with a Java method body that throws `UnsupportedOperationException`, naming the original native symbol. After re-packing with apktool, the result decompiles cleanly in jadx and shows the full structure of the program — which is what you actually want for analysis.

## Limitations

- Methods registered via `RegisterNatives` cannot be mapped from JNI symbols alone. The tool flags them and points at `JNI_OnLoad` for follow-up RE.
- ARM/ARM64/x86_64 ELF parsing is supported; obfuscated ELFs (UPX, custom packers) are reported as such but not unpacked.
- The DEX parser is intentionally minimal — it reads `class_def`/`method_id`/`encoded_method` only. It will not handle malformed DEX cleanly; corrupt input is reported, not retried.

## Development

```bash
pip install -e .[dev]
pytest
```

Tests cover the pure-function pieces (JNI mangling, ULEB128, DEX type descriptors). End-to-end behavior is exercised via small fixtures.
