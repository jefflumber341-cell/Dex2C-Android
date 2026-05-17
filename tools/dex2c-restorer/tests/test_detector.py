"""Smoke tests for the detector heuristics."""

from dex2c_restorer.detector import detect, is_user_class
from dex2c_restorer.models import JavaMethod, NativeSymbol


def _mk_method(cls, name, native=True, params=()):
    return JavaMethod(
        class_descriptor=cls,
        name=name,
        proto_shorty="V",
        proto_params=params,
        return_type="V",
        access_flags=0x100 if native else 0,
        dex_file="classes.dex",
    )


def test_is_user_class_true_for_app_packages():
    assert is_user_class("Lcom/example/Foo;")
    assert is_user_class("Lcom/musk/dex2c/MainActivity;")


def test_is_user_class_false_for_framework():
    assert not is_user_class("Landroid/app/Activity;")
    assert not is_user_class("Ljava/lang/String;")
    assert not is_user_class("Lkotlin/Unit;")


def test_detect_clean_apk_is_negative():
    methods = [
        _mk_method("Lcom/example/Foo;", "go", native=False),
        _mk_method("Lcom/example/Bar;", "do", native=False),
    ]
    d = detect(
        methods=methods,
        so_entries=[],
        manifest_strings=[],
        symbols_per_lib={},
    )
    assert not d.is_dex2c
    assert d.confidence < 0.5


def test_detect_dex2c_with_loader_and_libnc():
    methods = [
        _mk_method("Lcom/example/Foo;", "secret", native=True),
        _mk_method("Lamimo/dcc/DccApplication;", "<init>", native=False),
    ]
    libs = ["lib/arm64-v8a/libnc.so"]
    syms = {
        "lib/arm64-v8a/libnc.so": [
            NativeSymbol(name="JNI_OnLoad", soname="lib/arm64-v8a/libnc.so"),
            NativeSymbol(name="Java_com_example_Foo_secret", soname="lib/arm64-v8a/libnc.so"),
            NativeSymbol(name="Java_amimo_dcc_DccApplication_x", soname="lib/arm64-v8a/libnc.so"),
        ],
    }
    d = detect(
        methods=methods,
        so_entries=libs,
        manifest_strings=["amimo.dcc.DccApplication"],
        symbols_per_lib=syms,
    )
    assert d.is_dex2c
    assert d.confidence >= 0.7
    assert d.candidate_libs == libs
    assert d.custom_loader_class == "amimo.dcc.DccApplication"
