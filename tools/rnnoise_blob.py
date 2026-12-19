"""Turns RNNoise's generated src/rnnoise_data.c (xiph/rnnoise model tarball) into the compact binary weights
blob that rnnoise_model_from_buffer() reads (same layout as the project's write_weights.c: a 64-byte
"DNNw" header per array, data padded to 64 bytes).

The float copies of the int8 weights (kept in the C file only for debugging, DISABLE_DEBUG_FLOAT) are left
out, which makes the blob about 3 MB instead of about 9 MB.

usage: python tools/rnnoise_blob.py <rnnoise>/src/rnnoise_data.c app/src/main/assets/audio/rnnoise.bin
"""
import re, struct, sys

TYPES = {"float": (0, "f", 4), "int": (1, "i", 4), "opus_int8": (3, "b", 1)}

src = open(sys.argv[1], encoding="utf-8").read()
arrays = {}
for m in re.finditer(r"static const (float|int|opus_int8) (\w+)\[(\d+)\] = \{(.*?)\};", src, re.S):
    ctype, name, n, body = m.group(1), m.group(2), int(m.group(3)), m.group(4)
    vals = [v for v in body.replace("\n", " ").split(",") if v.strip()]
    assert len(vals) == n, (name, len(vals), n)
    arrays[name] = (ctype, vals)

# Order and set of arrays as listed in rnnoise_arrays[].
order = re.findall(r'\{"(\w+)",\s+WEIGHTS_\w+_TYPE', src)
int8_layers = {k[: -len("_weights_int8")] for k in arrays if k.endswith("_weights_int8")}
out = bytearray()
kept = 0
for name in order:
    if name.endswith("_weights_float") and name[: -len("_weights_float")] in int8_layers:
        continue  # debug copy of int8 weights
    ctype, vals = arrays[name]
    tid, fmt, size = TYPES[ctype]
    if ctype == "float":
        data = struct.pack("<%df" % len(vals), *[float(v) for v in vals])
    else:
        data = struct.pack("<%d%s" % (len(vals), fmt), *[int(v) for v in vals])
    block = (len(data) + 63) // 64 * 64
    nm = name.encode()
    assert len(nm) < 43
    out += b"DNNw" + struct.pack("<iiii", 0, tid, len(data), block) + nm + b"\0" * (44 - len(nm))
    out += data + b"\0" * (block - len(data))
    kept += 1
open(sys.argv[2], "wb").write(out)
print("arrays:", kept, "of", len(order), "bytes:", len(out))
