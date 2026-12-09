"""Shrink the textures inside .glb models: cap each at MAX px and store as JPEG (no alpha) or PNG (alpha).

Usage: python tools/shrink_glb.py app/src/main/assets/models/*.glb
Rewrites the files in place; geometry and materials are untouched.
"""
import io, json, struct, sys
from PIL import Image

MAX = 1024
JPEG_Q = 88

def has_alpha(im):
    if im.mode in ("RGBA", "LA"): return im.getchannel("A").getextrema()[0] < 255
    if im.mode == "P": return "transparency" in im.info
    return False

def shrink(path):
    b = open(path, "rb").read()
    jl = struct.unpack("<I", b[12:16])[0]
    j = json.loads(b[20:20 + jl])
    bin_start = 20 + jl + 8
    views = j["bufferViews"]
    blobs = [b[bin_start + v.get("byteOffset", 0): bin_start + v.get("byteOffset", 0) + v["byteLength"]] for v in views]
    for im in j.get("images", []):
        if "bufferView" not in im: continue
        src = blobs[im["bufferView"]]
        p = Image.open(io.BytesIO(src)); p.load()
        if max(p.size) > MAX: p = p.resize((min(MAX, p.width * MAX // max(p.size)), min(MAX, p.height * MAX // max(p.size))), Image.LANCZOS)
        out = io.BytesIO()
        if has_alpha(p):
            p.convert("RGBA").save(out, "PNG", optimize=True); mime = "image/png"
        else:
            p.convert("L" if p.mode == "L" else "RGB").save(out, "JPEG", quality=JPEG_Q, optimize=True); mime = "image/jpeg"
        if out.tell() < len(src):
            blobs[im["bufferView"]] = out.getvalue(); im["mimeType"] = mime
    data = bytearray()
    for v, blob in zip(views, blobs):
        while len(data) % 4: data.append(0)
        v["byteOffset"] = len(data); v["byteLength"] = len(blob); data += blob
    while len(data) % 4: data.append(0)
    j["buffers"][0]["byteLength"] = len(data)
    js = json.dumps(j, separators=(",", ":")).encode()
    js += b" " * ((4 - len(js) % 4) % 4)
    total = 12 + 8 + len(js) + 8 + len(data)
    out = struct.pack("<III", 0x46546C67, 2, total) + struct.pack("<II", len(js), 0x4E4F534A) + js + struct.pack("<II", len(data), 0x004E4942) + bytes(data)
    open(path, "wb").write(out)
    print(f"{path}: {len(b)} -> {len(out)} bytes")

for f in sys.argv[1:]: shrink(f)
