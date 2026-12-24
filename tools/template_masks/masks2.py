from masks import *
import masks

def nature(img):
    g = cv2.GaussianBlur(cv2.cvtColor(img, cv2.COLOR_BGR2GRAY), (5, 5), 0)
    dark = (g < 52).astype(np.uint8)
    runs = cv2.morphologyEx(dark, cv2.MORPH_OPEN, cv2.getStructuringElement(cv2.MORPH_RECT, (1, 241)))
    runs = cv2.morphologyEx(runs, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_RECT, (7, 31)))
    runs = cv2.morphologyEx(runs, cv2.MORPH_OPEN, cv2.getStructuringElement(cv2.MORPH_RECT, (11, 1)))
    runs[int(H * 0.66):] = 1
    return tidy(runs, 0.0, 0.0005)

def river(img):
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV)
    sky = (hsv[..., 2] > 80).astype(np.uint8)
    sky[int(H * 0.5):] = 0
    sky = cv2.morphologyEx(sky, cv2.MORPH_OPEN, np.ones((5, 5), np.uint8))
    n, lab, st, _ = cv2.connectedComponentsWithStats(sky, 4)
    sky = (lab == lab[10, int(W * 0.45)]).astype(np.uint8)
    m = 1 - sky
    gc = np.where(m > 0, cv2.GC_PR_FGD, cv2.GC_PR_BGD).astype(np.uint8)
    gc[cv2.erode(m, np.ones((9, 9), np.uint8)) > 0] = cv2.GC_FGD
    gc[cv2.erode(sky, np.ones((9, 9), np.uint8)) > 0] = cv2.GC_BGD
    gc[int(H * 0.5):] = cv2.GC_FGD
    return tidy(grab(img, gc), 0.0, 0.0005)

def healthy(img):
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV)
    white = ((hsv[..., 1] < 40) & (hsv[..., 2] > 185)).astype(np.uint8)
    pf = ellipse_mask(W * 0.50, H * 0.52, W * 0.36, H * 0.50, -8)
    sf = ellipse_mask(W * 0.52, H * 0.56, W * 0.22, H * 0.32, -8)
    sb = ((1 - pf) | (cv2.erode(white, np.ones((7, 7), np.uint8)) & (1 - sf))).astype(np.uint8)
    return tidy(seeded(img, pf, sf, sb), 0.2)

def hands(img):
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV).astype(np.int32)
    g = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY).astype(np.float32)
    var = cv2.blur(g * g, (15, 15)) - cv2.blur(g, (15, 15)) ** 2
    bg = ((hsv[..., 0] >= 14) & (hsv[..., 0] <= 32) & (hsv[..., 1] > 150) & (var < 60)).astype(np.uint8)
    bg = cv2.morphologyEx(bg, cv2.MORPH_OPEN, np.ones((9, 9), np.uint8))
    sure_bg = cv2.erode(bg, np.ones((21, 21), np.uint8))
    fg = 1 - bg
    sure_fg = cv2.erode(fg, np.ones((25, 25), np.uint8))
    return tidy(seeded(img, fg, sure_fg, sure_bg), 0.05)

if __name__=="__main__":
    masks.nature, masks.river, masks.healthy, masks.hands = nature, river, healthy, hands
    if __name__ == "__main__":
      pass
    fns0 = {"nature": nature, "river": river, "healthy": healthy, "thali": thali, "fry": hands, "ketchup": hands}
    for name, f in fns.items():
        img = cv2.imread(f"{name}.png"); m = f(img)
        cv2.imwrite(f"{name}_fg.png", soften(img, m))
        prev = img.copy(); prev[m == 0] = (prev[m == 0] * 0.15 + np.array([0, 0, 200]) * 0.5).astype(np.uint8)
        cv2.imwrite(f"{name}_check.jpg", cv2.resize(prev, (432, 540)))
    cv2.imwrite('checks.jpg', np.hstack([cv2.imread(f'{n}_check.jpg') for n in fns]))
