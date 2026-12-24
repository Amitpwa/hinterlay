import cv2, numpy as np
W, H = 1080, 1350

def grab(img, gc, it=6):
    bg, fg = np.zeros((1, 65), np.float64), np.zeros((1, 65), np.float64)
    cv2.grabCut(img, gc, None, bg, fg, it, cv2.GC_INIT_WITH_MASK)
    return np.isin(gc, (cv2.GC_FGD, cv2.GC_PR_FGD)).astype(np.uint8)

def tidy(m, keep_frac=0.02, hole=0.002):
    n, lab, st, _ = cv2.connectedComponentsWithStats(m, 8)
    if n > 1:
        big = st[1:, cv2.CC_STAT_AREA].max()
        m = np.isin(lab, [i for i in range(1, n) if st[i, cv2.CC_STAT_AREA] > keep_frac * big]).astype(np.uint8)
    inv = 1 - m; n, lab, st, _ = cv2.connectedComponentsWithStats(inv, 4)
    for i in range(1, n):
        if st[i, cv2.CC_STAT_AREA] < W * H * hole: m[lab == i] = 1
    return m

def bg_like(img, ref_pts, thr):
    lab = cv2.cvtColor(img, cv2.COLOR_BGR2LAB).astype(np.float32)
    ref = np.median(np.array([lab[y, x] for x, y in ref_pts]), 0)
    d = np.linalg.norm(lab - ref, axis=2)
    return d < thr

def nature(img):
    g = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY).astype(np.float32)
    v = cv2.blur(g, (9, 81))  # tall kernel keeps vertical trunks, washes out leaves
    m = (v < 48).astype(np.uint8)
    m[int(H * 0.62):] = 1  # ground and ferns in front
    m = cv2.morphologyEx(m, cv2.MORPH_OPEN, cv2.getStructuringElement(cv2.MORPH_RECT, (9, 41)))
    return m

def river(img):
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV)
    sky = (hsv[..., 2] > 110) & (hsv[..., 1] < 120)
    sky[int(H * 0.45):] = False
    sky = cv2.morphologyEx(sky.astype(np.uint8), cv2.MORPH_OPEN, np.ones((5, 5), np.uint8))
    # keep only the sky blob connected to the top centre
    n, lab, st, _ = cv2.connectedComponentsWithStats(sky, 4)
    top = lab[5, W // 2]
    sky = (lab == top).astype(np.uint8) if top else sky
    m = 1 - sky
    gc = np.where(m > 0, cv2.GC_PR_FGD, cv2.GC_PR_BGD).astype(np.uint8)
    gc[cv2.erode(m, np.ones((15, 15), np.uint8)) > 0] = cv2.GC_FGD
    gc[cv2.erode(1 - m, np.ones((15, 15), np.uint8)) > 0] = cv2.GC_BGD
    return grab(img, gc)

def seeded(img, prob_fg, sure_fg, sure_bg):
    gc = np.full((H, W), cv2.GC_PR_BGD, np.uint8)
    gc[prob_fg > 0] = cv2.GC_PR_FGD
    gc[sure_bg > 0] = cv2.GC_BGD
    gc[sure_fg > 0] = cv2.GC_FGD
    return grab(img, gc)

def ellipse_mask(cx, cy, ax, ay, ang=0):
    m = np.zeros((H, W), np.uint8); cv2.ellipse(m, (int(cx), int(cy)), (int(ax), int(ay)), ang, 0, 360, 1, -1); return m

def healthy(img):
    # plate: tall oval in the middle, slightly tilted
    pf = ellipse_mask(W * 0.50, H * 0.52, W * 0.33, H * 0.47, -8)
    sf = ellipse_mask(W * 0.50, H * 0.56, W * 0.22, H * 0.30, -8)
    sb = 1 - ellipse_mask(W * 0.50, H * 0.52, W * 0.40, H * 0.52, -8)
    return tidy(seeded(img, pf, sf, sb), 0.2)

def thali(img):
    cx, cy, r = W * 0.86, H * 0.50, W * 0.52
    pf = ellipse_mask(cx, cy, r, r)
    sf = ellipse_mask(cx, cy, r * 0.75, r * 0.75)
    sb = 1 - ellipse_mask(cx, cy, r * 1.12, r * 1.12)
    return tidy(seeded(img, pf, sf, sb), 0.2)

def yellow_bg(img):
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV).astype(np.int32)
    g = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY).astype(np.float32)
    var = cv2.blur(g * g, (15, 15)) - cv2.blur(g, (15, 15)) ** 2
    ref = bg_like(img, [(30, 30), (W - 30, 30), (30, H - 30), (W // 2, 40)], 22)
    return (ref & (var < 40)).astype(np.uint8)

def hands(img):
    bg = yellow_bg(img)
    sure_bg = cv2.erode(bg, np.ones((25, 25), np.uint8))
    fg = 1 - cv2.dilate(bg, np.ones((5, 5), np.uint8))
    sure_fg = cv2.erode(fg, np.ones((21, 21), np.uint8))
    return tidy(seeded(img, fg, sure_fg, sure_bg), 0.05)

def soften(img, m):
    a = cv2.GaussianBlur(m.astype(np.float32), (0, 0), 1.2)
    rgba = np.dstack([img, (np.clip(a, 0, 1) * 255).astype(np.uint8)])
    return rgba

if __name__ == "__main__":
    import sys
    fns = {"nature": nature, "river": river, "healthy": healthy, "thali": thali, "fry": hands, "ketchup": hands}
    for name in sys.argv[1:] or fns:
        img = cv2.imread(f"{name}.png")
        m = fns[name](img)
        cv2.imwrite(f"{name}_fg.png", soften(img, m))
        prev = img.copy(); prev[m == 0] = (prev[m == 0] * 0.25 + np.array([255, 0, 255]) * 0.0).astype(np.uint8)
        cv2.imwrite(f"{name}_check.jpg", cv2.resize(prev, (432, 540)))
        print(name, round(float(m.mean()), 3))
