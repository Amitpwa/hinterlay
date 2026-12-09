"""Rebuild the Inspire template photos and subject cut-outs at 1080x1350 from the full-size CC0 originals.

Usage: python tools/rebuild_templates.py <originals dir> <crops.json> <old templates dir> <out dir>
The old 800x1000 cut-outs seed the new masks; GrabCut on the full-res photo tightens them, a guided filter softens
the edge, and the edge colour is pulled from inside the subject so no background fringe shows.
"""
import json, os, sys
import cv2, numpy as np

W, H = 1080, 1350
orig_dir, crops_path, old_dir, out_dir = sys.argv[1:5]
crops = json.load(open(crops_path))
# Tighter framing than the old crop (x, y, width in original pixels); height = width * 1.25.
OVERRIDE = {"surfer": (1520, 640, 900)}

def box_filter(a, r): return cv2.boxFilter(a, -1, (2 * r + 1, 2 * r + 1))

def guided(I, p, r, eps):
    """He et al. guided filter: I = guide (HxWx3 float), p = alpha (HxW float)."""
    mI = box_filter(I, r); mp = box_filter(p, r)
    cov = box_filter(I * p[..., None], r) - mI * mp[..., None]
    var = np.empty(I.shape[:2] + (3, 3), np.float32)
    for i in range(3):
        for j in range(3):
            var[..., i, j] = box_filter(I[..., i] * I[..., j], r) - mI[..., i] * mI[..., j]
    var += eps * np.eye(3, dtype=np.float32)
    a = np.linalg.solve(var, cov[..., None])[..., 0]
    b = mp - (a * mI).sum(-1)
    return (box_filter(a, r) * I).sum(-1) + box_filter(b, r)

for name, c in crops.items():
    o = cv2.imread(f"{orig_dir}/{name}.jpg")
    old_x, old_y, old_w = c["x"], c["y"], 800 * c["s"]  # the seed crop: 800*s original pixels wide
    x, y, w = OVERRIDE.get(name, (old_x, old_y, old_w))
    h = w * 1.25
    M = np.float32([[W / w, 0, -x * W / w], [0, H / h, -y * H / h]])
    img = cv2.warpAffine(o, M, (W, H), flags=cv2.INTER_AREA if w > W else cv2.INTER_CUBIC, borderMode=cv2.BORDER_REFLECT)
    cv2.imwrite(f"{out_dir}/{name}.png", img)
    fgp = f"{old_dir}/{name}_fg.png"
    if not os.path.exists(fgp): continue
    old = cv2.imread(fgp, cv2.IMREAD_UNCHANGED)[..., 3].astype(np.float32) / 255
    # old mask pixels -> original pixels -> new crop pixels
    k = old_w / old.shape[1]  # seed mask pixels -> original pixels
    Mo = np.float32([[k * W / w, 0, (old_x - x) * W / w], [0, k * H / h, (old_y - y) * H / h]])
    seed = cv2.warpAffine(old, Mo, (W, H), flags=cv2.INTER_LINEAR)
    hard = (seed > 0.5).astype(np.uint8)
    band = max(6, W // 60)
    ker = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * band + 1, 2 * band + 1))
    gc = np.full((H, W), cv2.GC_BGD, np.uint8)
    gc[cv2.dilate(hard, ker) > 0] = cv2.GC_PR_BGD
    gc[hard > 0] = cv2.GC_PR_FGD
    gc[cv2.erode(hard, ker) > 0] = cv2.GC_FGD
    bg, fg = np.zeros((1, 65), np.float64), np.zeros((1, 65), np.float64)
    cv2.grabCut(img, gc, None, bg, fg, 5, cv2.GC_INIT_WITH_MASK)
    m = np.isin(gc, (cv2.GC_FGD, cv2.GC_PR_FGD)).astype(np.uint8)
    # keep only the biggest blobs (drop specks), fill small holes
    n, lab, st, _ = cv2.connectedComponentsWithStats(m, 8)
    if n > 1:
        keep = [i for i in range(1, n) if st[i, cv2.CC_STAT_AREA] > 0.02 * st[1:, cv2.CC_STAT_AREA].max()]
        m = np.isin(lab, keep).astype(np.uint8)
    inv = 1 - m; n, lab, st, _ = cv2.connectedComponentsWithStats(inv, 4)
    for i in range(1, n):
        if st[i, cv2.CC_STAT_AREA] < W * H * 0.002: m[lab == i] = 1
    I = img.astype(np.float32) / 255
    a = np.clip(guided(I, m.astype(np.float32), 4, 1e-3), 0, 1)
    a[a < 0.04] = 0; a[a > 0.96] = 1
    # edge colour: replace each semi-transparent pixel's colour with the nearest solid subject colour (no fringe)
    solid = (a > 0.95).astype(np.uint8)
    inner = cv2.inpaint(img, (1 - solid) * 255, 3, cv2.INPAINT_TELEA) if solid.any() else img
    col = np.where((a > 0.95)[..., None], img, inner)
    rgba = np.dstack([col, (a * 255).astype(np.uint8)])
    cv2.imwrite(f"{out_dir}/{name}_fg.png", rgba)
    print(name, "fg coverage", round(float(a.mean()), 3))
