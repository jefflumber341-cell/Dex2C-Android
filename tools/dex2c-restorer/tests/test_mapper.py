"""Mapper tests."""

from dex2c_restorer.mapper import map_methods
from dex2c_restorer.models import JavaMethod, NativeSymbol


def _native(cls, name, params=()):
    return JavaMethod(
        class_descriptor=cls,
        name=name,
        proto_shorty="V",
        proto_params=params,
        return_type="V",
        access_flags=0x100,
        dex_file="classes.dex",
    )


def test_long_form_match_wins():
    m = _native("Lcom/example/Foo;", "go", ("I",))
    syms = {
        "lib/arm64-v8a/libnc.so": [
            NativeSymbol(name="Java_com_example_Foo_go", soname="lib/arm64-v8a/libnc.so"),
            NativeSymbol(name="Java_com_example_Foo_go__I", soname="lib/arm64-v8a/libnc.so"),
        ]
    }
    out = map_methods([m], syms, libs_have_jni_onload={"lib/arm64-v8a/libnc.so": True})
    assert len(out) == 1
    r = out[0]
    assert r.match_kind == "long"
    assert any(s.name == "Java_com_example_Foo_go__I" for s in r.matched_symbols)


def test_short_only_match():
    m = _native("Lcom/example/Foo;", "go")
    syms = {
        "lib/arm64-v8a/libnc.so": [
            NativeSymbol(name="Java_com_example_Foo_go", soname="lib/arm64-v8a/libnc.so"),
        ]
    }
    out = map_methods([m], syms, libs_have_jni_onload={"lib/arm64-v8a/libnc.so": False})
    assert out[0].match_kind == "short"


def test_ambiguous_short_in_two_libs():
    m = _native("Lcom/example/Foo;", "go")
    syms = {
        "lib/arm64-v8a/libnc.so": [
            NativeSymbol(name="Java_com_example_Foo_go", soname="lib/arm64-v8a/libnc.so"),
        ],
        "lib/armeabi-v7a/libnc.so": [
            NativeSymbol(name="Java_com_example_Foo_go", soname="lib/armeabi-v7a/libnc.so"),
        ],
    }
    out = map_methods([m], syms, libs_have_jni_onload={
        "lib/arm64-v8a/libnc.so": False,
        "lib/armeabi-v7a/libnc.so": False,
    })
    # Same symbol exported in two ABI variants is normal — but our naive index
    # reports both as candidates. The mapper marks that as ambiguous.
    assert out[0].match_kind == "ambiguous"
    assert len(out[0].matched_symbols) == 2


def test_dynamic_when_jni_onload_present():
    m = _native("Lcom/example/Foo;", "secret")
    syms = {"lib/arm64-v8a/libnc.so": [
        NativeSymbol(name="JNI_OnLoad", soname="lib/arm64-v8a/libnc.so"),
    ]}
    out = map_methods([m], syms, libs_have_jni_onload={"lib/arm64-v8a/libnc.so": True})
    assert out[0].match_kind == "dynamic"


def test_unmapped_when_nothing_matches():
    m = _native("Lcom/example/Foo;", "secret")
    syms = {"lib/arm64-v8a/libnc.so": []}
    out = map_methods([m], syms, libs_have_jni_onload={"lib/arm64-v8a/libnc.so": False})
    assert out[0].match_kind == "unmapped"
