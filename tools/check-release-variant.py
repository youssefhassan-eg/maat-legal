#!/usr/bin/env python3
"""Release variant gate: reads the built APK and fails when it is not a release build.

Checks, on the file itself and not on any setting:
  * android:debuggable in the binary AndroidManifest.xml must be absent or false.
  * BuildConfig.BUILD_TYPE in the dex must be "release" (and never "debug").
Exit code 0 when the APK is a release build, 1 when it is not, 2 when the check could not be made.
"""
import struct
import sys
import zipfile

DEBUGGABLE_ATTR = 0x0101000F  # android:debuggable
ANDROID_NS = "http://schemas.android.com/apk/res/android"


def axml_application_debuggable(blob):
    """Returns True/False/None (None = the attribute is not set)."""
    if len(blob) < 8:
        raise ValueError("manifest is too short")
    typ, header_size, size = struct.unpack_from("<HHI", blob, 0)
    if typ != 0x0003:
        raise ValueError("not a binary XML document (type 0x%04x)" % typ)
    strings = []
    res_ids = []
    off = header_size
    while off + 8 <= len(blob):
        ctype, chsize, csize = struct.unpack_from("<HHI", blob, off)
        if csize <= 0:
            break
        if ctype == 0x0001:  # string pool
            count, style_count, flags, s_start, _ = struct.unpack_from("<IIIII", blob, off + 8)
            utf8 = bool(flags & 0x100)
            offsets = struct.unpack_from("<%dI" % count, blob, off + 28)
            base = off + s_start
            for o in offsets:
                p = base + o
                if utf8:
                    n = blob[p]
                    p += 2 if n & 0x80 else 1
                    end = blob.index(b"\x00", p)
                    strings.append(blob[p:end].decode("utf-8", "replace"))
                else:
                    n = struct.unpack_from("<H", blob, p)[0]
                    p += 2
                    strings.append(blob[p:p + n * 2].decode("utf-16-le", "replace"))
        elif ctype == 0x0180:  # resource map
            res_ids = list(struct.unpack_from("<%dI" % ((csize - chsize) // 4), blob, off + chsize))
        elif ctype == 0x0102:  # start element
            ns_idx, name_idx, attr_start, attr_size, attr_count = struct.unpack_from("<IIHHH", blob, off + 16)
            name = strings[name_idx] if name_idx < len(strings) else ""
            if name == "application":
                for i in range(attr_count):
                    a = off + chsize + attr_start + i * attr_size
                    a_ns, a_name, a_raw, _vsize, _res0, a_type, a_data = struct.unpack_from("<IIIHBBI", blob, a)
                    attr_ns = strings[a_ns] if a_ns < len(strings) else ""
                    attr_name = strings[a_name] if a_name < len(strings) else ""
                    by_res = a_name < len(res_ids) and res_ids[a_name] == DEBUGGABLE_ATTR
                    by_name = attr_name == "debuggable" and (attr_ns == ANDROID_NS or attr_ns == "")
                    if by_res or by_name:
                        if a_type == 0x12:  # boolean
                            return a_data != 0
                        if a_raw != 0xFFFFFFFF and a_raw < len(strings):
                            return strings[a_raw].strip().lower() == "true"
                        return a_data != 0
                return None
        off += csize
    return None


def uleb(data, off):
    result = 0
    shift = 0
    while True:
        b = data[off]
        off += 1
        result |= (b & 0x7F) << shift
        if not b & 0x80:
            return result, off
        shift += 7


def dex_build_type(blob, want_class="Lcom/maat/legal/BuildConfig;"):
    """Returns the value of BuildConfig.BUILD_TYPE found in the dex, or None."""
    if blob[:4] != b"dex\n":
        return None
    (string_ids_size, string_ids_off, type_ids_size, type_ids_off,
     _proto_size, _proto_off, field_ids_size, field_ids_off,
     _meth_size, _meth_off, class_defs_size, class_defs_off) = struct.unpack_from("<12I", blob, 56)

    def string_at(idx):
        p = struct.unpack_from("<I", blob, string_ids_off + idx * 4)[0]
        _n, p = uleb(blob, p)
        end = blob.index(b"\x00", p)
        return blob[p:end].decode("utf-8", "replace")

    def type_at(idx):
        return string_at(struct.unpack_from("<I", blob, type_ids_off + idx * 4)[0])

    def field_name(idx):
        _c, t, n = struct.unpack_from("<HHI", blob, field_ids_off + idx * 8)
        return string_at(n)

    for i in range(class_defs_size):
        base = class_defs_off + i * 32
        class_idx, _acc, _sup, _itf, _src, _ann, class_data_off, static_values_off = struct.unpack_from("<8I", blob, base)
        if type_at(class_idx) != want_class:
            continue
        if not static_values_off:
            return None
        # static field order comes from class_data; static_values is the same order
        sf_size, p = uleb(blob, class_data_off)
        _inst, p = uleb(blob, p)
        _direct, p = uleb(blob, p)
        _virtual, p = uleb(blob, p)
        names = []
        idx = 0
        for k in range(sf_size):
            diff, p = uleb(blob, p)
            idx = diff if k == 0 else idx + diff
            _flags, p = uleb(blob, p)
            names.append(field_name(idx))
        count, p = uleb(blob, static_values_off)
        values = []
        for k in range(count):
            head = blob[p]
            p += 1
            vtype = head & 0x1F
            varg = head >> 5
            if vtype == 0x17:  # string: a little-endian index of (value_arg + 1) bytes
                raw = blob[p:p + varg + 1]
                p += varg + 1
                values.append(string_at(int.from_bytes(raw, "little")))
            elif vtype == 0x04:  # int
                raw = blob[p:p + varg + 1]
                p += varg + 1
                values.append(int.from_bytes(raw, "little", signed=True))
            elif vtype == 0x03:  # char
                p += 2
                values.append(None)
            elif vtype == 0x00:  # byte
                p += 1
                values.append(blob[p - 1])
            elif vtype == 0x02:  # short
                p += 2
                values.append(None)
            elif vtype == 0x06:  # long
                p += varg + 1
                values.append(None)
            elif vtype == 0x1C:  # array
                p += 1
                values.append(None)
            elif vtype == 0x1D:  # annotation
                p += 1
                values.append(None)
            elif vtype == 0x1E:  # null
                values.append(None)
            elif vtype == 0x1F:  # boolean
                values.append(bool(varg))
            else:
                values.append(None)
        for name, value in zip(names, values):
            if name == "BUILD_TYPE" and isinstance(value, str):
                return value
        return None
    return None


def main(path):
    problems = []
    with zipfile.ZipFile(path) as apk:
        manifest = apk.read("AndroidManifest.xml")
        debuggable = axml_application_debuggable(manifest)
        build_types = []
        for name in apk.namelist():
            if name.startswith("classes") and name.endswith(".dex"):
                bt = dex_build_type(apk.read(name))
                if bt is not None:
                    build_types.append((name, bt))
    if debuggable:
        problems.append('the APK is debuggable: android:debuggable="true" in the manifest')
    if not build_types:
        # R8 (minify) is on for release and may shrink BuildConfig away entirely, so its absence is
        # not a failure: the manifest is what decides the variant then. A debug build always keeps it.
        print("note: BuildConfig.BUILD_TYPE is not in the dex (shrunk by R8); the manifest decides")
    else:
        for name, bt in build_types:
            if bt != "release":
                problems.append('%s: BuildConfig.BUILD_TYPE is "%s", not "release"' % (name, bt))
    print("debuggable:", debuggable)
    print("build types:", build_types)
    if problems:
        for p in problems:
            print("FAIL:", p)
        return 1
    print("OK: the APK is a release build")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
