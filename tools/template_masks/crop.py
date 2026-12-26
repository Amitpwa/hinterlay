import cv2, sys
src = r'C:/Users/ashut/AppData/Local/Temp/claude/5e6e044d77147d8a/9f6dae45-3af1-4575-9a54-32987186997a/images/'
# name: (file, y offset as a fraction of the spare height: 0 = keep top, 1 = keep bottom)
JOBS = {"nature": (1, 0.5), "river": (2, 0.0), "healthy": (3, 0.5), "thali": (4, 0.75), "fry": (5, 0.3), "ketchup": (6, 0.0)}
for name, (i, f) in JOBS.items():
    im = cv2.imread(f"{src}{i}.webp")
    h, w = im.shape[:2]
    ch = int(round(w * 1.25)); y = int((h - ch) * f)
    crop = im[y:y + ch]
    out = cv2.resize(crop, (1080, 1350), interpolation=cv2.INTER_LANCZOS4)
    if w < 1080:  # mild unsharp after upscaling a small source
        blur = cv2.GaussianBlur(out, (0, 0), 1.2); out = cv2.addWeighted(out, 1.35, blur, -0.35, 0)
    cv2.imwrite(f"{name}.png", out); print(name, w, h, y)
