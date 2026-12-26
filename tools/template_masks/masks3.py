from masks2 import *
def nature(img):
    g = cv2.GaussianBlur(cv2.cvtColor(img, cv2.COLOR_BGR2GRAY), (5, 5), 0)
    dark = (g < 62).astype(np.uint8)
    runs = cv2.morphologyEx(dark, cv2.MORPH_OPEN, cv2.getStructuringElement(cv2.MORPH_RECT, (1, 181)))
    runs = cv2.morphologyEx(runs, cv2.MORPH_CLOSE, cv2.getStructuringElement(cv2.MORPH_RECT, (9, 41)))
    runs = cv2.morphologyEx(runs, cv2.MORPH_OPEN, cv2.getStructuringElement(cv2.MORPH_RECT, (15, 1)))
    runs[int(H * 0.66):] = 1
    return tidy(runs, 0.0, 0.0005)
def river(img):
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV)
    sky = (hsv[..., 2] > 80).astype(np.uint8); sky[int(H * 0.5):] = 0
    sky = cv2.morphologyEx(sky, cv2.MORPH_OPEN, np.ones((5, 5), np.uint8))
    n, lab, st, _ = cv2.connectedComponentsWithStats(sky, 4)
    keep = [i for i in range(1, n) if st[i, cv2.CC_STAT_TOP] < 5 and st[i, cv2.CC_STAT_AREA] > 2000]
    sky = np.isin(lab, keep).astype(np.uint8); m = 1 - sky
    gc = np.where(m > 0, cv2.GC_PR_FGD, cv2.GC_PR_BGD).astype(np.uint8)
    gc[cv2.erode(m, np.ones((9, 9), np.uint8)) > 0] = cv2.GC_FGD
    gc[cv2.erode(sky, np.ones((9, 9), np.uint8)) > 0] = cv2.GC_BGD
    gc[int(H * 0.5):] = cv2.GC_FGD
    return tidy(grab(img, gc), 0.0, 0.0005)
def healthy(img):
    hsv = cv2.cvtColor(img, cv2.COLOR_BGR2HSV)
    white = ((hsv[..., 1] < 22) & (hsv[..., 2] > 200)).astype(np.uint8)
    pf = ellipse_mask(W * 0.50, H * 0.52, W * 0.36, H * 0.50, -8)
    nonwhite = (pf & (1 - white)).astype(np.uint8)
    nonwhite = cv2.morphologyEx(nonwhite, cv2.MORPH_CLOSE, np.ones((15, 15), np.uint8))
    n, lab, st, _ = cv2.connectedComponentsWithStats(nonwhite, 8)
    big = 1 + int(np.argmax(st[1:, cv2.CC_STAT_AREA]))
    plate = (lab == big).astype(np.uint8)
    sb = ((1 - pf) | cv2.erode(white, np.ones((9, 9), np.uint8))).astype(np.uint8)
    return tidy(seeded(img, plate, cv2.erode(plate, np.ones((31, 31), np.uint8)), sb & (1 - cv2.erode(plate, np.ones((31,31),np.uint8)))), 0.2)
fns = {"nature": nature, "river": river, "healthy": healthy}
for name, f in fns.items():
    img = cv2.imread(f"{name}.png"); m = f(img)
    cv2.imwrite(f"{name}_fg.png", soften(img, m))
    prev = img.copy(); prev[m == 0] = (prev[m == 0] * 0.15 + np.array([0, 0, 200]) * 0.5).astype(np.uint8)
    cv2.imwrite(f"{name}_check.jpg", cv2.resize(prev, (432, 540)))
cv2.imwrite('checks3.jpg', np.hstack([cv2.imread(f'{n}_check.jpg') for n in fns]))
