"""Tests for JNI symbol mangling/demangling."""

from dex2c_restorer.jni import (
    decode_jni_symbol,
    decode_jni_symbol_with_classes,
    encode_long,
    encode_short,
)


# ---------------------------------------------------------------------------
# encode_short
# ---------------------------------------------------------------------------

def test_encode_short_simple():
    assert encode_short("Lcom/example/Foo;", "doStuff") == "Java_com_example_Foo_doStuff"


def test_encode_short_dotted_class():
    # callers may pass either internal or dotted form
    assert encode_short("com.example.Foo", "doStuff") == "Java_com_example_Foo_doStuff"


def test_encode_short_underscore_in_method():
    assert encode_short("Lcom/example/Foo;", "do_stuff") == "Java_com_example_Foo_do_1stuff"


def test_encode_short_underscore_in_class():
    assert encode_short("Lcom/foo_bar/Baz;", "go") == "Java_com_foo_1bar_Baz_go"


def test_encode_short_unicode():
    # 'é' = U+00E9 -> _000e9
    assert encode_short("Lcom/Ex;", "fooé") == "Java_com_Ex_foo_000e9"


def test_encode_short_dollar_signs():
    # '$' = U+0024 -> _00024
    assert encode_short("Lcom/Ex$Inner;", "go") == "Java_com_Ex_00024Inner_go"


# ---------------------------------------------------------------------------
# encode_long
# ---------------------------------------------------------------------------

def test_encode_long_one_object_arg():
    sym = encode_long("Lcom/example/Foo;", "doStuff", ("Landroid/os/Bundle;",))
    assert sym == "Java_com_example_Foo_doStuff__Landroid_os_Bundle_2"


def test_encode_long_no_args():
    sym = encode_long("Lcom/example/Foo;", "doStuff", ())
    assert sym == "Java_com_example_Foo_doStuff__"


def test_encode_long_array_and_primitive():
    sym = encode_long("Lcom/example/Foo;", "go", ("[I", "Ljava/lang/String;"))
    assert sym == "Java_com_example_Foo_go___3ILjava_lang_String_2"


# ---------------------------------------------------------------------------
# decode_jni_symbol
# ---------------------------------------------------------------------------

def test_decode_short_basic():
    out = decode_jni_symbol("Java_com_example_Foo_doStuff")
    assert out["method"] == "doStuff"
    assert out["arg_sig"] is None
    # Without context, the splitter picks the LAST unescaped underscore as the
    # boundary, which gives us the right answer here.
    assert out["class"] == "com/example/Foo"


def test_decode_long_with_args():
    out = decode_jni_symbol("Java_com_example_Foo_doStuff__Landroid_os_Bundle_2")
    assert out["method"] == "doStuff"
    assert out["class"] == "com/example/Foo"
    assert out["arg_sig"] == "Landroid/os/Bundle;"


def test_decode_underscore_in_method_with_known_classes():
    sym = "Java_com_example_Foo_do_1stuff"
    out = decode_jni_symbol_with_classes(sym, {"com/example/Foo"})
    assert out["class"] == "com/example/Foo"
    assert out["method"] == "do_stuff"


def test_decode_underscore_in_class_with_known_classes():
    # Original class is "com/foo_bar/Baz", method "go"
    sym = "Java_com_foo_1bar_Baz_go"
    out = decode_jni_symbol_with_classes(sym, {"com/foo_bar/Baz"})
    assert out["class"] == "com/foo_bar/Baz"
    assert out["method"] == "go"


# ---------------------------------------------------------------------------
# Round-trip
# ---------------------------------------------------------------------------

def test_round_trip_short():
    samples = [
        ("Lcom/musk/dex2c/MainActivity;", "onCreate"),
        ("Lcom/foo_bar/baz/Klass;", "do_thing"),
        ("Lcom/x/Y$Inner;", "method"),
    ]
    for cls, mth in samples:
        sym = encode_short(cls, mth)
        decoded = decode_jni_symbol_with_classes(
            sym,
            {cls[1:-1] if cls.startswith("L") else cls.replace(".", "/")},
        )
        assert decoded["method"] == mth, sym
