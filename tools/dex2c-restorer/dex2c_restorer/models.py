"""Pure data models. No I/O, no heavy imports — safe to import from anywhere."""

from __future__ import annotations

from dataclasses import dataclass, field, asdict
from typing import Optional


# ---------------------------------------------------------------------------
# DEX-side types
# ---------------------------------------------------------------------------

@dataclass(frozen=True)
class JavaMethod:
    """A Java method as seen in a DEX file."""

    class_descriptor: str          # e.g. "Lcom/musk/dex2c/MainActivity;"
    name: str                      # e.g. "onCreate"
    proto_shorty: str              # JNI-style shorty, e.g. "VL"
    proto_params: tuple            # tuple of type descriptors, e.g. ("Landroid/os/Bundle;",)
    return_type: str               # type descriptor, e.g. "V"
    access_flags: int              # raw DEX access flags
    dex_file: str                  # source DEX entry name in the APK, e.g. "classes.dex"

    @property
    def is_native(self) -> bool:
        # DEX ACC_NATIVE = 0x100
        return bool(self.access_flags & 0x100)

    @property
    def is_static(self) -> bool:
        return bool(self.access_flags & 0x008)

    @property
    def class_dotted(self) -> str:
        s = self.class_descriptor
        if s.startswith("L") and s.endswith(";"):
            s = s[1:-1]
        return s.replace("/", ".")

    @property
    def signature(self) -> str:
        return f"{self.class_descriptor}->{self.name}({''.join(self.proto_params)}){self.return_type}"


@dataclass(frozen=True)
class NativeSymbol:
    """An exported symbol in an ELF .so file."""

    name: str                      # e.g. "Java_com_musk_dex2c_MainActivity_onCreate"
    soname: str                    # APK entry, e.g. "lib/arm64-v8a/libnc.so"
    address: Optional[int] = None  # VMA of the symbol if available
    size: Optional[int] = None
    binding: Optional[str] = None  # "GLOBAL" / "WEAK" / ...
    visibility: Optional[str] = None


# ---------------------------------------------------------------------------
# Mapping & detection
# ---------------------------------------------------------------------------

@dataclass
class MethodMapping:
    """A single native Java method mapped to its native implementation (or unmapped)."""

    method: JavaMethod
    matched_symbols: list = field(default_factory=list)  # list[NativeSymbol]
    match_kind: str = "unmapped"
    # values: "short", "long", "ambiguous", "dynamic", "unmapped"
    notes: str = ""

    def to_dict(self):
        return {
            "method": _method_to_dict(self.method),
            "matched_symbols": [asdict(s) for s in self.matched_symbols],
            "match_kind": self.match_kind,
            "notes": self.notes,
        }


@dataclass
class Detection:
    """Outcome of running the Dex2C heuristics on an APK."""

    is_dex2c: bool
    confidence: float             # 0.0 – 1.0
    signals: list = field(default_factory=list)   # list[str], human-readable
    candidate_libs: list = field(default_factory=list)  # list[str], APK entries
    custom_loader_class: Optional[str] = None     # e.g. "amimo.dcc.DccApplication"

    def to_dict(self):
        return asdict(self)


@dataclass
class Report:
    apk_path: str
    apk_sha256: str
    apk_size: int
    detection: Detection
    methods_total: int
    native_methods_total: int
    mappings: list = field(default_factory=list)  # list[MethodMapping]
    libs: list = field(default_factory=list)      # list[str]
    warnings: list = field(default_factory=list)  # list[str]
    tool_version: str = ""

    def to_dict(self):
        return {
            "apk_path": self.apk_path,
            "apk_sha256": self.apk_sha256,
            "apk_size": self.apk_size,
            "detection": self.detection.to_dict(),
            "methods_total": self.methods_total,
            "native_methods_total": self.native_methods_total,
            "mappings": [m.to_dict() for m in self.mappings],
            "libs": list(self.libs),
            "warnings": list(self.warnings),
            "tool_version": self.tool_version,
        }


def _method_to_dict(m: JavaMethod) -> dict:
    return {
        "class_descriptor": m.class_descriptor,
        "class_dotted": m.class_dotted,
        "name": m.name,
        "proto_params": list(m.proto_params),
        "return_type": m.return_type,
        "access_flags": m.access_flags,
        "is_native": m.is_native,
        "is_static": m.is_static,
        "dex_file": m.dex_file,
        "signature": m.signature,
    }
