#!/usr/bin/env python3
"""Compiles each pattern in regex-patterns.tsv with ICU, the regular expression engine on Android.

Java accepts a few patterns that ICU turns away, like a "?" after "\\b". On a phone such a pattern
throws as soon as its object loads, so this check fails the build instead.
Usage: icu-regex-check.py app/build/regex-patterns.tsv
"""
import ctypes, glob, re, sys

libs = sorted(glob.glob("/usr/lib/x86_64-linux-gnu/libicui18n.so.*") + glob.glob("/lib/x86_64-linux-gnu/libicui18n.so.*"))
versioned = [l for l in libs if re.search(r"\.so\.\d+$", l)]
if not versioned:
    print("::warning title=ICU check::ICU library not found, so Android regex check skipped")
    sys.exit(0)
path = versioned[-1]
major = re.search(r"\.so\.(\d+)$", path).group(1)
lib = ctypes.CDLL(path)
open_ = getattr(lib, "uregex_open_" + major)
close = getattr(lib, "uregex_close_" + major)


class ParseError(ctypes.Structure):
    _fields_ = [("line", ctypes.c_int32), ("offset", ctypes.c_int32),
                ("pre", ctypes.c_uint16 * 16), ("post", ctypes.c_uint16 * 16)]


open_.restype = ctypes.c_void_p
open_.argtypes = [ctypes.c_void_p, ctypes.c_int32, ctypes.c_uint32,
                  ctypes.POINTER(ParseError), ctypes.POINTER(ctypes.c_int)]
close.argtypes = [ctypes.c_void_p]


def unescape(s):
    return re.sub(r"\\(.)", lambda m: {"n": "\n", "t": "\t", "\\": "\\"}.get(m.group(1), m.group(0)), s)


count = bad = 0
with open(sys.argv[1], encoding="utf-8") as f:
    for line in f:
        where, flags, pattern = line.rstrip("\n").split("\t", 2)
        pattern = unescape(pattern)
        # Java's CASE_INSENSITIVE, COMMENTS, MULTILINE and DOTALL have the same numbers in ICU.
        icu_flags = int(flags) & (2 | 4 | 8 | 32)
        data = pattern.encode("utf-16-le")
        buf = ctypes.create_string_buffer(data, len(data) + 2)
        err, status = ParseError(), ctypes.c_int(0)
        handle = open_(buf, len(data) // 2, icu_flags, ctypes.byref(err), ctypes.byref(status))
        count += 1
        if status.value > 0:
            bad += 1
            print(f"::error title=Regex fails on Android::{where} (ICU error {status.value} at character {err.offset}): {pattern[:160]}")
        if handle:
            close(handle)
print(f"Checked {count} patterns with ICU {major}: {bad} would fail on a phone")
sys.exit(1 if bad else 0)
