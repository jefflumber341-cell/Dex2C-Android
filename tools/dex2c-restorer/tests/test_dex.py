"""Tests for the DEX low-level primitives."""

import pytest

from dex2c_restorer.dex import read_sleb128, read_uleb128, parse_header


# ---------------------------------------------------------------------------
# ULEB128
# ---------------------------------------------------------------------------

def test_uleb128_zero():
    assert read_uleb128(b"\x00", 0) == (0, 1)


def test_uleb128_single_byte():
    assert read_uleb128(b"\x7f", 0) == (127, 1)


def test_uleb128_two_bytes():
    # 128 = 0x80 -> 0x80 0x01
    assert read_uleb128(b"\x80\x01", 0) == (128, 2)
    # 16384 = 0x4000 -> 0x80 0x80 0x01
    assert read_uleb128(b"\x80\x80\x01", 0) == (16384, 3)


def test_uleb128_truncated_raises():
    with pytest.raises(ValueError):
        read_uleb128(b"\x80", 0)


def test_uleb128_offset_advances():
    buf = b"\x05\x80\x01"
    v1, p1 = read_uleb128(buf, 0)
    v2, p2 = read_uleb128(buf, p1)
    assert v1 == 5
    assert v2 == 128
    assert p2 == 3


# ---------------------------------------------------------------------------
# SLEB128
# ---------------------------------------------------------------------------

def test_sleb128_zero_and_positive():
    assert read_sleb128(b"\x00", 0) == (0, 1)
    assert read_sleb128(b"\x05", 0) == (5, 1)


def test_sleb128_negative():
    # -1 == 0x7f
    assert read_sleb128(b"\x7f", 0) == (-1, 1)
    # -2 == 0x7e
    assert read_sleb128(b"\x7e", 0) == (-2, 1)


# ---------------------------------------------------------------------------
# Header sanity
# ---------------------------------------------------------------------------

def test_parse_header_rejects_too_short():
    with pytest.raises(ValueError):
        parse_header(b"\x00" * 16)


def test_parse_header_rejects_bad_magic():
    buf = b"NotDexFile" + b"\x00" * 0x80
    with pytest.raises(ValueError):
        parse_header(buf)
